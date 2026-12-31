package dev.uns.client;

import java.lang.classfile.*;
import java.lang.classfile.instruction.InvokeInstruction;
import java.lang.classfile.instruction.FieldInstruction;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.Vec3;

/** Pure chat/alias checks, real ray-shape checks and bytecode checks of new 26.3 hooks. */
public final class ClientExtrasVerification {
    private static int checks;
    private static void equal(Object actual,Object expected,String name) {checks++;if(!Objects.equals(actual,expected)) throw new AssertionError(name+": "+actual+" != "+expected);}
    private static ClassModel model(String name) throws Exception {try(var in=ClientExtrasVerification.class.getClassLoader().getResourceAsStream(name+".class")) {if(in==null) throw new AssertionError("Missing "+name);return ClassFile.of().parse(in.readAllBytes());}}
    private static void method(String owner,String name,String descriptor) throws Exception {
        equal(model(owner).methods().stream().anyMatch(m->m.methodName().stringValue().equals(name) && m.methodType().stringValue().equals(descriptor)),true,"26.3 method "+owner+"."+name);
    }
    private static void call(String owner,String method,String targetOwner,String targetName,String descriptor) throws Exception {
        boolean found=model(owner).methods().stream().filter(m->m.methodName().stringValue().equals(method)).flatMap(m->m.code().stream()).flatMap(c->c.elementStream()).anyMatch(e->e instanceof InvokeInstruction i && i.owner().asInternalName().equals(targetOwner) && i.name().stringValue().equals(targetName) && i.type().stringValue().equals(descriptor));
        equal(found,true,"26.3 injection site "+method+" -> "+targetName);
    }
    public static void main(String[] args) throws Exception {
        call("dev/uns/client/UnsClient","onInitializeClient","dev/uns/client/ForgeRelaySync","init","()V");
        call("dev/uns/client/ForgeRelaySync","request","java/net/http/HttpClient","sendAsync","(Ljava/net/http/HttpRequest;Ljava/net/http/HttpResponse$BodyHandler;)Ljava/util/concurrent/CompletableFuture;");
        equal(model("dev/uns/client/ForgeRelaySync").methods().stream().flatMap(m->m.code().stream()).flatMap(c->c.elementStream())
            .noneMatch(e->e instanceof InvokeInstruction i && (i.name().stringValue().equals("sendCommand") || i.owner().asInternalName().equals("dev/uns/client/LtrClient") || i.owner().asInternalName().equals("dev/uns/client/LoadingTroll"))),true,"forge phone sync is independent of prank execution and permissions");
        for(String s:List.of("SLAYER QUEST COMPLETE!","§a§lSLAYER QUEST COMPLETE!","  Boss slain!  ","BOSS SLAIN","YOU COCOONED YOUR SLAYER BOSS","\u00a0§aBoss slain!\u200b")) equal(SlayerMessages.completed(s),true,"completion formatting");
        for(String s:List.of("Player: SLAYER QUEST COMPLETE!","[NPC] Maddox: Boss slain!","SLAYER QUEST STARTED!","Your Pickaxe ability is ready!","","SLAYER QUEST FAILED!")) equal(SlayerMessages.completed(s),false,"unrelated chat");
        equal(SlayerMessages.failed("§cSLAYER QUEST FAILED!"),true,"formatted failure");
        equal(SlayerMessages.failed("Your Slayer Quest has been cancelled!"),true,"cancelled quest");
        equal(SlayerMessages.spawned("§cSLAYER BOSS! The Voidgloom Seraph spawned!"),true,"formatted boss spawn");
        equal(SlayerMessages.spawned("Player: SLAYER BOSS! The Voidgloom Seraph spawned!"),false,"player spawn message rejected");
        equal(ShortcutRules.expand("/warp dungeon_hub",""),"/warp dungeon_hub","plain alias");
        equal(ShortcutRules.expand(" /p "," warp "),"/p warp","argument append");
        equal(ShortcutRules.expand("Hello","party"),"Hello party","chat alias");
        equal(ShortcutRules.expand("/command\n/another",""),null,"single-line restriction");
        equal(ShortcutRules.expand(" ",""),null,"blank target");
        equal(ShortcutRules.expand("x".repeat(257),""),null,"packet length bound");
        for(String s:List.of("dh","my_command","r2")) equal(ShortcutRules.validName(s),true,"valid alias");
        for(String s:List.of("uns","larp","i","unsupdater","has spaces","","/bad")) equal(ShortcutRules.validName(s),false,"reserved or invalid alias");
        String renderer="net/minecraft/client/renderer/FirstPersonHandsAndItemsRenderer";
        call(renderer,"submitArmWithItem","com/mojang/blaze3d/vertex/PoseStack","pushPose","()V");
        call(renderer,"submitArmWithItem","net/minecraft/client/renderer/item/ItemStackRenderState","submit","(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;III)V");
        call(renderer,"swingArm","com/mojang/blaze3d/vertex/PoseStack","translate","(FFF)V");
        call(renderer,"renderPlayerArm",renderer,"renderPlayerHand","(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;ILnet/minecraft/world/entity/HumanoidArm;Lnet/minecraft/client/renderer/state/level/PlayerRenderState;)V");
        method("net/minecraft/world/entity/LivingEntity","getModifiedSwingDuration","(Lnet/minecraft/world/item/component/SwingAnimation;)I");
        method("net/minecraft/world/entity/LivingEntity","getCurrentSwing","()Lnet/minecraft/world/entity/LivingEntity$SwingDescription;");
        method("net/minecraft/world/entity/LivingEntity","getSwingAnimation","(F)F");
        String miningMode="net/minecraft/client/multiplayer/MultiPlayerGameMode";
        method(miningMode,"startDestroyBlock","(Lnet/minecraft/core/BlockPos;Lnet/minecraft/core/Direction;)Z");
        method(miningMode,"continueDestroyBlock","(Lnet/minecraft/core/BlockPos;Lnet/minecraft/core/Direction;)Z");
        method(miningMode,"stopDestroyBlock","()V");
        call(miningMode,"continueDestroyBlock",miningMode,"startDestroyBlock","(Lnet/minecraft/core/BlockPos;Lnet/minecraft/core/Direction;)Z");
        equal(model(miningMode).fields().stream().anyMatch(f->f.fieldName().stringValue().equals("destroyDelay") && f.fieldType().stringValue().equals("I")),true,"viewmodel delay shadow matches current Minecraft");
        equal(model(miningMode).fields().stream().anyMatch(f->f.fieldName().stringValue().equals("isDestroying") && f.fieldType().stringValue().equals("Z")),true,"viewmodel mining-state shadow matches current Minecraft");
        call("net/minecraft/client/gui/screens/PauseScreen","createPauseMenu","net/minecraft/client/gui/components/Button","builder","(Lnet/minecraft/network/chat/Component;Lnet/minecraft/client/gui/components/Button$OnPress;)Lnet/minecraft/client/gui/components/Button$Builder;");
        var hands=model("net/minecraft/client/player/FirstPersonHandsAndItems");
        for(String field:List.of("mainHandHeight","offHandHeight","oMainHandHeight","oOffHandHeight")) equal(hands.fields().stream().anyMatch(f->f.fieldName().stringValue().equals(field)),true,"equip-state field "+field);
        net.minecraft.SharedConstants.tryDetectVersion();net.minecraft.server.Bootstrap.bootStrap();
        var profileMessage=dev.vy.betterpv.client.UnsChat.message("Example",0xFFFFFF);
        equal(profileMessage.getString(),"[UNS] Example","profile viewer uses shared UNS branding");
        var profilePrefix=profileMessage.getSiblings().getFirst();
        equal(profilePrefix.getStyle().isBold(),true,"profile prefix is bold");
        equal(profilePrefix.getStyle().getColor().getValue(),0xAA00AA,"profile prefix is dark purple");
        equal(profileMessage.getSiblings().getLast().getStyle().isBold(),false,"profile message body is normal weight");
        for(String text:List.of("Mining Speed: +120","Damage: +100","This grants Mining Speed VII","Beacon V","NPC Sell: 1,000 coins","Sharpness VII, Description text","Sharpness VII, ")) {
            var original=net.minecraft.network.chat.Component.literal(text).withStyle(net.minecraft.ChatFormatting.GREEN);
            equal(GlowingEnchants.recolor(original)==original,true,"glowing enchants preserve stats, descriptions and unknown rows");
        }
        var maxEnchant=GlowingEnchants.recolor(net.minecraft.network.chat.Component.literal("Sharpness VII"));
        equal(maxEnchant.getString(),"Sharpness VII","max enchant text is preserved");
        var enchantColors=new HashSet<Integer>();
        maxEnchant.visit((style,text)->{if(!text.isBlank()) {equal(style.isBold(),true,"max enchant letters bold");enchantColors.add(style.getColor().getValue());}return Optional.empty();},net.minecraft.network.chat.Style.EMPTY);
        equal(enchantColors.size()>1,true,"max enchant has per-character rainbow colors");
        var nearMax=GlowingEnchants.recolor(net.minecraft.network.chat.Component.literal("Sharpness VI"));
        nearMax.visit((style,text)->{if(!text.isBlank()) {equal(style.getColor().getValue(),0xFFAA00,"near-max enchant uses original gold");equal(style.isBold(),true,"near-max enchant bold");}return Optional.empty();},net.minecraft.network.chat.Style.EMPTY);
        String triviaOwner="dev/uns/client/dungeon/Trivia";
        method(triviaOwner,"onMessage","(Lnet/minecraft/network/chat/Component;Z)Lnet/minecraft/network/chat/Component;");
        equal(model(triviaOwner).methods().stream().filter(m->m.methodName().stringValue().equals("onMessage"))
            .flatMap(m->m.code().stream()).flatMap(c->c.elementStream()).noneMatch(e->e instanceof InvokeInstruction i
                && Set.of("sendSystemMessage","addClientSystemMessage","addMessage").contains(i.name().stringValue())),true,"Trivia rewrites in place and cannot re-inject chat");
        equal(model(triviaOwner).methods().stream().filter(m->m.methodName().stringValue().equals("<init>"))
            .flatMap(m->m.code().stream()).flatMap(c->c.elementStream()).anyMatch(e->e instanceof FieldInstruction f
                && f.name().stringValue().equals("MODIFY_GAME")),true,"Trivia uses Fabric's component replacement event");
        call(triviaOwner,"onMessage","dev/uns/client/dungeon/TriviaChat","recolorChoice","(Lnet/minecraft/network/chat/Component;Ljava/util/List;)Lnet/minecraft/network/chat/Component;");
        call("dev/uns/client/dungeon/DungeonChat","add","net/minecraft/client/gui/components/ChatComponent","addClientSystemMessage","(Lnet/minecraft/network/chat/Component;)V");
        for(String owner:List.of("DungeonRun","DungeonHistory","WaterboardOneFlow"))
            equal(model("dev/uns/client/dungeon/"+owner).methods().stream().flatMap(m->m.code().stream()).flatMap(c->c.elementStream())
                .noneMatch(e->e instanceof InvokeInstruction i && i.name().stringValue().equals("sendSystemMessage")),true,"local dungeon output bypasses receive events: "+owner);
        for(String letter:List.of("ⓐ","ⓑ","ⓒ")) {
            var wrong=net.minecraft.network.chat.Component.literal("     "+letter+" Wrong Answer");
            var rewritten=dev.uns.client.dungeon.TriviaChat.recolorChoice(wrong,List.of("New Necromancer"));
            equal(rewritten.getString(),wrong.getString(),"Trivia answer text and indentation preserved");
            equal(rewritten.getSiblings().getFirst().getStyle().getColor().getValue(),0xffaa00,"Trivia choice letter stays gold");
            equal(rewritten.getSiblings().getLast().getStyle().getColor().getValue(),0xff5555,"wrong Trivia answer marked red");
            equal(dev.uns.client.dungeon.TriviaChat.recolorChoice(wrong,List.of())==wrong,true,"unknown Trivia solution leaves original untouched");
            var correct=net.minecraft.network.chat.Component.literal("     "+letter+" New Necromancer").withStyle(net.minecraft.ChatFormatting.GREEN);
            equal(dev.uns.client.dungeon.TriviaChat.recolorChoice(correct,List.of("New Necromancer"))==correct,true,"correct Trivia answer retains original component");
        }
        for(String text:List.of("   What is the status of Bonzo?","[STATUE] Oruo the Omniscient: Player answered Question #1 correctly!","Player:      ⓐ Wrong Answer","Party > Player:      ⓑ Wrong Answer","Your Pickaxe ability is ready!")) {
            var original=net.minecraft.network.chat.Component.literal(text);
            equal(dev.uns.client.dungeon.TriviaChat.recolorChoice(original,List.of("New Necromancer"))==original,true,"unrelated chat is not rewritten by Trivia");
        }
        net.minecraft.network.chat.Component repeated=net.minecraft.network.chat.Component.literal("     ⓐ Wrong Answer");
        for(int i=0;i<10000;i++) repeated=dev.uns.client.dungeon.TriviaChat.recolorChoice(repeated,List.of("New Necromancer"));
        equal(repeated.getString(),"     ⓐ Wrong Answer","repeated Trivia rewriting remains bounded without recursion or growing text");
        var donatedLine=ItemInfoTooltips.museumLine(MuseumItemInfo.Status.DONATED);
        var missingLine=ItemInfoTooltips.museumLine(MuseumItemInfo.Status.NOT_DONATED);
        var unknownLine=ItemInfoTooltips.museumLine(MuseumItemInfo.Status.UNSYNCED);
        equal(donatedLine.getString(),"Museum: ✔ Donated","donated museum checkmark");
        equal(missingLine.getString(),"Museum: ✘ Not donated","missing museum cross");
        equal(donatedLine.getSiblings().getLast().getStyle().getColor().getValue(),0x55ff55,"donated checkmark is green");
        equal(missingLine.getSiblings().getLast().getStyle().getColor().getValue(),0xff5555,"missing cross is red");
        equal(donatedLine.getSiblings().stream().allMatch(c->c.getStyle().isBold()),true,"both parts of donated line bold");
        equal(missingLine.getSiblings().stream().allMatch(c->c.getStyle().isBold()),true,"both parts of missing line bold");
        equal(unknownLine.getString(),"Museum: Unknown - open Museum to sync","unknown museum data is not falsely marked missing");
        equal(unknownLine.getSiblings().stream().noneMatch(c->c.getStyle().isBold()),true,"unsynced prompt stays neutral");
        equal(dev.vy.betterpv.client.gui.nav.PvTab.values().length,15,"all fifteen original profile tabs included");
        equal(dev.vy.betterpv.client.gui.nav.PvTab.routeFromCommandArg("pets").tab(),dev.vy.betterpv.client.gui.nav.PvTab.PETS,"profile page alias opens pets");
        equal(dev.vy.betterpv.client.gui.nav.PvTab.routeFromCommandArg("museum").tab(),dev.vy.betterpv.client.gui.nav.PvTab.MUSEUM,"profile page alias opens museum");
        var profileCommand=PlayerProfileViewer.command().build();
        equal(profileCommand.getLiteral(),"pv","namespaced profile alias is /uns pv");
        equal(profileCommand.getChild("player").getChild("page")!=null,true,"player and page profile arguments supported");
        dev.vy.betterpv.client.ProfileViewerOpener.canOpen=()->false;
        equal(dev.vy.betterpv.client.ProfileViewerOpener.tryHandleChatCommand("/pv Player"),false,"disabled viewer does not swallow chat command clicks");
        equal(dev.vy.betterpv.client.ProfileViewerOpener.tryHandleStyle(net.minecraft.network.chat.Style.EMPTY),false,"disabled viewer leaves normal chat actions alone");
        dev.vy.betterpv.client.ProfileViewerOpener.tick(null);
        dev.vy.betterpv.client.ProfileViewerOpener.open("Player");
        dev.vy.betterpv.client.ProfileViewerOpener.canOpen=()->true;
        equal(dev.vy.betterpv.client.gui.SecretBanTrigger.matches("B4nM3"),false,"profile names cannot trigger fake ban prank");
        equal(LoadingTroll.isActive(),false,"loading a profile does not start the local prank");
        for(int first:new int[]{900,1000,1100}) for(int second:new int[]{500,750,1000}) {
            var sequence=new LoadingTroll.Timeline(first,second);
            equal(sequence.advance(0),LoadingTroll.Action.CLOSE_PROFILE,"original local first step");
            equal(sequence.advance(first-1),LoadingTroll.Action.NONE,"original first delay respected");
            equal(sequence.advance(first),LoadingTroll.Action.NONE,"first wait transitions without skipping a tick");
            equal(sequence.advance(first+50),LoadingTroll.Action.SEND_LIMBO,"original local limbo step");
            equal(sequence.advance(first+50+second-1),LoadingTroll.Action.NONE,"original second delay respected");
            equal(sequence.advance(first+50+second),LoadingTroll.Action.NONE,"second wait transitions on its own tick");
            equal(sequence.advance(first+100+second),LoadingTroll.Action.SHOW_SCREEN,"local fake-ban screen after original waits");
            equal(sequence.advance(first+1000+second),LoadingTroll.Action.NONE,"local prank cannot repeat automatically");
            equal(sequence.done(),true,"local sequence completes");
            var remoteSequence=new LoadingTroll.Timeline(first,second,true);
            int remoteScreens=0,remoteLimboCommands=0;
            for(int now=0;now<5000;now+=50) {
                var action=remoteSequence.advance(now,now>=4000);
                equal(action!=LoadingTroll.Action.SHOW_SCREEN && action!=LoadingTroll.Action.CLOSE_PROFILE,true,"remote sequence never runs local disconnect or closes menus");
                if(action==LoadingTroll.Action.SEND_LIMBO) remoteLimboCommands++;
                if(action==LoadingTroll.Action.REMOTE_SCREEN) {remoteScreens++;equal(now>=4000,true,"remote overlay waits for menus to close");}
            }
            equal(remoteScreens,1,"one visual overlay per remote invitation");
            equal(remoteLimboCommands,1,"one fixed Limbo request per remote invitation");
        }
        for(int i=0;i<1000;i++) {
            String id=LoadingTroll.randomBanId();
            equal(id.matches("[A-Z0-9]{7}") && id.chars().anyMatch(Character::isDigit) && id.chars().anyMatch(Character::isLetter),true,"original mixed seven-character ban ID");
        }
        var ban=LoadingTroll.reasonMessage("A1B2C3D");
        equal(ban.getString(),"You are temporarily banned for 29d 23h 59m 58s from this server!\n\nReason: Cheating through the use of unfair game advantages.\nFind out more: https://www.hypixel.net/appeal\nBan ID: #A1B2C3D\nSharing your Ban ID may affect the processing of your appeal!","user's fake-ban text preserved");
        equal(ban.getSiblings().getFirst().getStyle().getColor().getValue(),0xff5555,"original red ban heading");
        var appeal=ban.getSiblings().stream().filter(c->c.getStyle().getClickEvent() instanceof net.minecraft.network.chat.ClickEvent.OpenUrl).findFirst().orElseThrow();
        equal(((net.minecraft.network.chat.ClickEvent.OpenUrl)appeal.getStyle().getClickEvent()).uri().toString(),"https://www.youtube.com/watch?v=dQw4w9WgXcQ","original Rickroll link retained without fetching music");
        equal(appeal.getStyle().isUnderlined(),true,"original appeal underline retained");
        equal(appeal.getStyle().getColor().getValue(),0x55ffff,"original aqua appeal color retained");
        for(String methodName:List.of("tickRemote","showRemote","onClose"))
            equal(model("dev/uns/client/LoadingTroll").methods().stream().filter(m->m.methodName().stringValue().equals(methodName)).flatMap(m->m.code().stream()).flatMap(c->c.elementStream())
                .noneMatch(e->e instanceof InvokeInstruction i && Set.of("disconnect","sendChat","startLocal","showLocal").contains(i.name().stringValue())),true,"remote route never disconnects or invokes local prank: "+methodName);
        equal(LtrClient.consentKey(java.util.UUID.fromString("00000000-0000-0000-0000-000000000001")).startsWith("ltrRemoteLimboConsent.v2."),true,"new Limbo behavior requires fresh permission");
        call("dev/uns/client/LoadingTroll","extractRenderState","dev/uns/client/LoadingTroll","extractBackground","(Lnet/minecraft/client/gui/GuiGraphicsExtractor;IIF)V");
        call("dev/uns/client/LoadingTroll","startLocal","net/minecraft/client/Minecraft","execute","(Ljava/lang/Runnable;)V");
        call("dev/uns/client/LoadingTroll","startRemote","net/minecraft/client/Minecraft","execute","(Ljava/lang/Runnable;)V");
        call("dev/uns/client/LtrClient","received","dev/uns/client/LoadingTroll","startRemote","(Ljava/lang/String;)V");
        equal(model("dev/uns/client/LtrClient").methods().stream().filter(m->m.methodName().stringValue().equals("received")).flatMap(m->m.code().stream()).flatMap(c->c.elementStream())
            .noneMatch(e->e instanceof InvokeInstruction i && i.name().stringValue().equals("startLocal")),true,"relay messages cannot activate the local disconnect sequence");
        for(String uri:List.of("ws://62.84.182.232:25567","http://example.com","wss://secret@example.com","wss://example.com?token=secret","wss://example.com/#fragment","file:///tmp/relay","wss://example.com:0","wss://example.com:99999"))
            equal(LtrRelayProtocol.secure(java.net.URI.create(uri)),false,"unsafe relay URI rejected");
        var tls=java.net.URI.create("wss://relay.example.com/ltr");
        equal(LtrRelayProtocol.secure(tls),true,"trusted WSS endpoint accepted");
        equal(LtrRelayProtocol.ENDPOINT,"wss://relay.struns.top","secure relay address is built in");
        var bundledTokens=new HashSet<String>();
        for(String name:List.of("3v4s","totalynoteren","spa6","benjamincarrre","Felip9980","Filip9980")) {
            var preset=LtrBundledAccounts.forPlayer(name);
            equal(preset!=null,true,"requested private relay account is bundled");
            equal(preset.username(),name,"server account spelling preserved");
            equal(preset.token().matches("[0-9a-f]{64}"),true,"bundled relay password format");
            equal(bundledTokens.add(preset.token()),true,"each account has its own password");
            equal(LtrBundledAccounts.forPlayer(name.toUpperCase(Locale.ROOT)),preset,"Minecraft name case resolves to canonical relay account");
            equal(preset.toString().contains(preset.token()),false,"account debug text does not reveal password");
        }
        equal(LtrBundledAccounts.forPlayer("UnlistedAccount"),null,"unknown accounts cannot borrow another preset");
        equal(LtrBundledAccounts.forPlayer(null),null,"missing account is not authenticated");
        call("dev/uns/client/LtrClient","load","dev/uns/client/LtrBundledAccounts","forPlayer","(Ljava/lang/String;)Ldev/uns/client/LtrBundledAccounts$Account;");
        boolean plaintextRejected=false;try {LtrRelayProtocol.auth(java.net.URI.create("ws://62.84.182.232:25567"),"Player","test-only-placeholder");} catch(IllegalArgumentException expected) {plaintextRejected=true;}
        equal(plaintextRejected,true,"authentication cannot be encoded for public WS");
        var authJson=com.google.gson.JsonParser.parseString(LtrRelayProtocol.auth(tls,"Player","test-only-placeholder")).getAsJsonObject();
        equal(authJson.keySet(),Set.of("type","username","token"),"actual relay authentication fields");
        equal(authJson.get("type").getAsString(),"auth","actual relay authentication type");
        var requestJson=com.google.gson.JsonParser.parseString(LtrRelayProtocol.request("Friend")).getAsJsonObject();
        equal(requestJson.keySet(),Set.of("type","target"),"actual relay request fields");
        equal(requestJson.get("type").getAsString(),"birthday_request","actual relay request type");
        equal(LtrRelayProtocol.read("{\"type\":\"authenticated\"}").kind(),LtrRelayProtocol.Kind.AUTHENTICATED,"actual authentication acknowledgement");
        equal(LtrRelayProtocol.read("{\"type\":\"birthday_invite\",\"from\":\"Friend\"}").sender(),"Friend","actual invitation sender");
        equal(LtrRelayProtocol.read("{\"type\":\"delivered\"}").kind(),LtrRelayProtocol.Kind.DELIVERED,"actual delivery acknowledgement");
        equal(LtrRelayProtocol.read(LtrRelayProtocol.optIn(true)).enabled(),true,"true opt-in sent in server's boolean form");
        equal(LtrRelayProtocol.read(LtrRelayProtocol.optIn(false)).enabled(),false,"opt-out explicitly advertised after reconnect");
        for(String frame:List.of("[]","null","broken","{\"type\":\"birthday_invite\",\"from\":\"bad name\"}","{\"type\":\"command\",\"command\":\"limbo\"}","{\"type\":\"opt_in\",\"enabled\":\"true\"}","x".repeat(4097)))
            equal(LtrRelayProtocol.read(frame).kind(),LtrRelayProtocol.Kind.IGNORE,"malformed or unsupported relay frame ignored");
        equal(LtrRelayProtocol.read("{\"type\":\"error\",\"message\":\"SENSITIVE TEST DATA\"}").error().contains("SENSITIVE"),false,"untrusted error text and possible secrets never echoed");
        equal(LtrRelayProtocol.retryDelay(1),1000L,"first reconnect backoff");equal(LtrRelayProtocol.retryDelay(99),30000L,"reconnect backoff capped");
        equal(LtrClient.consentKey(UUID.fromString("00000000-0000-0000-0000-000000000001")).equals(LtrClient.consentKey(UUID.fromString("00000000-0000-0000-0000-000000000002"))),false,"consent is scoped to the Minecraft account");
        method("net/minecraft/client/gui/screens/Screen","clickCommandAction","(Lnet/minecraft/client/player/LocalPlayer;Ljava/lang/String;Lnet/minecraft/client/gui/screens/Screen;)V");
        method("net/minecraft/client/gui/screens/ChatScreen","handleComponentClicked","(Lnet/minecraft/network/chat/Style;Z)Z");
        call("net/minecraft/client/renderer/item/ItemModelResolver","appendItemLayers","net/minecraft/client/renderer/item/ItemModelResolver","getItemModel","(Lnet/minecraft/resources/Identifier;)Lnet/minecraft/client/renderer/item/ItemModel;");
        equal(model("net/minecraft/client/multiplayer/ClientHandshakePacketListenerImpl").methods().stream().anyMatch(m->m.methodName().stringValue().equals("<init>")),true,"profile connection hook constructor exists");
        equal(model("net/minecraft/client/gui/screens/ConnectScreen").methods().stream().anyMatch(m->m.methodName().stringValue().equals("startConnecting")),true,"profile connection gate hook exists");
        var rescue=new RescueRoutes();
        equal(rescue.routes.get("barb").keySet(),Set.of("A","B","C","D","S1","S2"),"all original Barbarian tiers");
        equal(rescue.routes.get("mage").keySet(),Set.of("A","B","C","D"),"all original supported Mage tiers");
        equal(rescue.route("mage","S",1).isEmpty(),true,"unsupported Mage S is explicit, never substituted");
        equal(rescue.route("barb","S",1).size(),20,"original S1 route");
        equal(rescue.route("barb","S",2).size(),60,"original S2 route");
        for(var faction:rescue.routes.values()) for(var route:faction.values()) {
            equal(route.isEmpty(),false,"bundled parkour is nonempty");
            equal(route.stream().allMatch(p->Double.isFinite(p.x) && Double.isFinite(p.y) && Double.isFinite(p.z)),true,"finite original route coordinates");
        }
        for(String faction:List.of("Mage","Barbarian")) {
            var board=rescue.named("Quest Board ("+faction+")");var agent=rescue.named("Undercover Agent ("+faction+")");
            equal(board!=null && agent!=null,true,"original named graph destinations");
            equal(rescue.path(board,agent,false).isEmpty(),false,"agent reachable through island graph");
            for(var route:rescue.routes.get(faction.equals("Mage")?"mage":"barb").values()) {
                var path=rescue.path(agent,route.getFirst(),true);
                equal(path.isEmpty(),false,"parkour start reachable while avoiding guards");
                equal(path.subList(0,path.size()-1).stream().noneMatch(p->RescueRoutes.unsafe(p.subtract(.5,.5,.5))),true,"original unsafe graph nodes excluded");
            }
        }
        for(String[] example:new String[][]{{"§aⒸ §eRescue Mission","C"},{"§5Ⓐ §cRescue Mission","A"},{"Ⓢ Rescue Mission","S"},{"Ⓑ Rescue Mission","B"},{"Ⓓ Rescue Mission","D"}})
            equal(RescueRoutes.tier(example[0]),example[1],"circled tier read from Rescue slot 22");
        equal(RescueRoutes.tier("Player: Ⓐ Rescue Mission"),null,"unrelated name not a quest tier");
        equal(RescueRoutes.tier("Rescue Mission"),null,"unknown tier not invented");
        var progression=new RescueRoutes.Progress(List.of(new Vec3(0,0,0),new Vec3(10,0,0),new Vec3(20,0,0),new Vec3(30,0,0)));
        equal(progression.update(new Vec3(50,1,0),true),false,"no progress before starting");
        equal(progression.visible,false,"path hidden far from start");
        progression.update(new Vec3(.5,1,.5),true);progression.update(new Vec3(.5,1,.5),true);
        equal(progression.current,0,"original start activation");
        progression.update(new Vec3(10.5,1,.5),false);equal(progression.current,0,"airborne proximity cannot complete a platform");
        progression.update(new Vec3(10.5,1,.5),true);equal(progression.current,1,"grounded platform detection");
        equal(progression.preview(new Vec3(15.5,1,.5),2),new Vec3(25,0,0),"original moving look-ahead platform");
        equal(progression.update(new Vec3(30.5,1,.5),true),true,"reaching final platform ends mission route");
        progression.reset();equal(progression.current,-1,"capture resets route");equal(progression.visible,false,"capture hides old parkour");
        equal(RescueSolver.color(0,0,false,0x3c0000ff),0x3c0000ff,"original translucent blue retained");
        equal(RescueSolver.color(0,0,true,0),RescueSolver.color(12,4000,true,0),"original rainbow index and time cycle");
        equal(ActualGameChat.isPlayerMessage("Party > [MVP+] Player: You left the area and failed your rescue mission."),true,"player mission imitation rejected");
        equal(ActualGameChat.isPlayerMessage("[NPC] Undercover Agent: Here's what you need to do."),false,"real NPC dialogue accepted");
        for(String sale:List.of("You sold Enchanted Mithril for 1,234,567!","[Bazaar] Sold 64x Mithril for +1,234,567!",
            "Sold items for $12,345,678.90","+123,456,789","1,234,567,890","Claimed 1,234,567,890,123,456!",
            "You received 1 234 567","Sale completed: 12 345 678","Bazaar order: 10, 100, 200",
            "You sold 12 items for 100 200 300","You bought items for 10, 100, 200", "-1,234,567"))
            equal(ChatWaypointRules.parse(sale).isEmpty(),true,"sales and grouped money do not create waypoints");
        equal(ChatWaypointRules.parse("coords: 123,100,200").orElseThrow(),new ChatWaypointRules.Coordinates(123,100,200),"explicit compact coordinate triple remains supported");
        equal(ChatWaypointRules.parse("Party > [MVP++] Player: 123, 100, 200").orElseThrow(),new ChatWaypointRules.Coordinates(123,100,200),"ordinary spaced coordinates remain supported");
        equal(ChatWaypointRules.parse("123,64,-456").orElseThrow(),new ChatWaypointRules.Coordinates(123,64,-456),"unambiguous compact coordinates remain supported");
        equal(ChatWaypointRules.parse("You sold items here: X: 123 Y: 100 Z: 200").orElseThrow(),new ChatWaypointRules.Coordinates(123,100,200),"explicit axes are not lost to sale-related wording");
        equal(5+FishingHotspots.DEFAULT_OPACITY,80,"hotspot fill defaults to eighty percent");
        call("dev/uns/client/NotificationHud","draw","dev/uns/client/DropTitleMotion","at","(JJZ)Ldev/uns/client/DropTitleMotion$Frame;");
        method("net/minecraft/client/gui/GuiGraphicsExtractor","blit","(Lcom/mojang/renderpearl/api/pipeline/RenderPipeline;Lnet/minecraft/resources/Identifier;IIFFIIIIIII)V");
        call("dev/uns/client/DashboardTexture","draw","net/minecraft/client/gui/GuiGraphicsExtractor","blit","(Lcom/mojang/renderpearl/api/pipeline/RenderPipeline;Lnet/minecraft/resources/Identifier;IIFFIIIIIII)V");
        equal(DropTitleMotion.at(0,2000,true).alpha(),0f,"drop title starts transparent");
        equal(DropTitleMotion.at(500,1500,true),new DropTitleMotion.Frame(1,1,0),"drop title rests at normal size");
        var fadingTitle=DropTitleMotion.at(1800,125,true);
        equal(fadingTitle.alpha()>0 && fadingTitle.alpha()<1 && fadingTitle.y()<0,true,"drop title fades and slides upward");
        equal(DropTitleMotion.at(0,2000,false),new DropTitleMotion.Frame(1,1,0),"animation toggle restores static title");
        equal(DropTitleMotion.at(2000,0,true).alpha(),0f,"expired drop title transparent");
        for(int ms=0;ms<=2000;ms+=10) {var frame=DropTitleMotion.at(ms,2000-ms,true);equal(Float.isFinite(frame.alpha()) && frame.alpha()>=0 && frame.alpha()<=1 && frame.scale()>.8f && frame.scale()<1.1f,true,"bounded smooth title motion");}
        call("dev/uns/client/QuickFish","useRod","net/minecraft/client/multiplayer/MultiPlayerGameMode","useItem","(Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/InteractionHand;)Lnet/minecraft/world/InteractionResult;");
        var rare=DropRecordRules.parse("RARE DROP! (2x Glacite Jewel) (+123% Magic Find)","3v4s").orElseThrow();
        equal(rare.name(),"Glacite Jewel","rare log item name");equal(rare.count(),2L,"rare log quantity");equal(rare.magicFind(),"+123% Magic Find","Magic Find read from game message");
        equal(DropRecordRules.parse("CRAZY RARE DROP! Overflux Capacitor (+55.5% Magic Find)","3v4s").orElseThrow().count(),1L,"single rare drop");
        equal(DropRecordRules.parse("RARE DROP! Wolf Tooth x32","3v4s").orElseThrow().count(),32L,"suffix drop count");
        equal(DropRecordRules.parse("Party > Player: RARE DROP! Core","3v4s").isEmpty(),true,"player drop imitation ignored");
        equal(DropRecordRules.parse("RARE REWARD! Other found Gemstone!","3v4s").isEmpty(),true,"other player's reward ignored");
        equal(DropRecordRules.magicFind("No bonus here"),"","no fabricated Magic Find");
        for(String raw:List.of("CRAZY RARE DROP! (Judgement Core) (+170%  Magic Find)","CRAZY RARE DROP! (Judgement Core) (+170% ✯ Magic Find)","CRAZY RARE DROP! (Judgement Core) (+170%\u00a0\u00a0Magic Find)","CRAZY RARE DROP! (Judgement Core) (Magic Find: +170%)"))
            equal(DropRecordRules.magicFind(raw),"+170% Magic Find","real Judgement Core bonus spacing and decorations");
        equal(RareDropTitle.caption("CRAZY RARE DROP!",net.minecraft.network.chat.Component.literal("Judgement Core"),1,"+170% Magic Find",net.minecraft.network.chat.Component.literal(" "+RareDropTitle.earnedPriceCaption(1000000d))).getString(),"CRAZY RARE DROP! (Judgement Core) (+170% Magic Find) (+1,000,000 coins)","exact requested rare-drop title layout");
        equal(DropRecordRules.magicFind("RARE DROP! Goblin Egg (+74✯ Magic Find)"),"+74% Magic Find","Hypixel star bonus becomes a percentage");
        equal(DropRecordRules.magicFind("§b(+55.5§r✯ Magic Find)"),"+55.5% Magic Find","formatted decimal Magic Find bonus");
        equal(DropRecordRules.magicFind("CRAZY RARE DROP! (Judgement Core) (+170\uE01A Magic Find)"),"+170% Magic Find","private-font Magic Find icon is parsed");
        equal(DropRecordRules.magicFind("RARE DROP! Goblin Egg (+74\uE01A)"),"+74% Magic Find","icon-only game Magic Find bonus is parsed");
        equal(RareDropTitle.caption(net.minecraft.network.chat.Component.literal("Glacite Jewel"),1,"",net.minecraft.network.chat.Component.literal(" (+2,000 coins)")).getString(),"Glacite Jewel (+2,000 coins)","missing server bonus never renders an unavailable placeholder or fabricated stat");
        equal(RareDropTitle.caption(net.minecraft.network.chat.Component.literal("Goblin Egg"),1,"74% Magic Find",net.minecraft.network.chat.Component.literal(" "+RareDropTitle.earnedPriceCaption(1000d))).getString(),"Goblin Egg (74% Magic Find) (+1,000 coins)","title order is item then Magic Find then earned coins");
        equal(RareDropTitle.earnedPriceCaption(4000d),"(+4,000 coins)","earned coins use plus inside parentheses");
        equal(RareDropTitle.earnedPriceCaption(null),"(Price unavailable)","unpriced title remains explicit");
        var logRecord=new RareDropLog.Entry(12345,"GLACITE_JEWEL","Glacite Jewel",2,4000d,"NPC sell","+123% Magic Find","DWARVEN_MINES");
        equal(new com.google.gson.Gson().fromJson(new com.google.gson.Gson().toJson(logRecord),RareDropLog.Entry.class),logRecord,"drop history serialization round trip");
        for(String label:List.of("Hotspot","+5% Sea Creature Chance","+10 Fishing Speed","Chance of Frog Shard","+7.5% Trophy Chance")) equal(HotspotRules.label(label),true,"hotspot label recognition");
        for(String label:List.of("Player: Hotspot","+100 Mining Speed","Fishing Rod","")) equal(HotspotRules.label(label),false,"unrelated labels rejected");
        equal(HotspotRules.color(1,.4117647f,.7058824f),0xff69b4,"overlay uses observed particle pink");
        equal(HotspotRules.maxRadius("CRIMSON_ISLE"),5f,"lava hotspot radius limit");
        var radius=new HotspotRules.Samples();radius.add(3,5);radius.add(3,5);equal(radius.radius(),0f,"unconfirmed hotspot not drawn");radius.add(3,5);equal(radius.radius(),3f,"radius confirmed by repeated particles");
        radius.add(4,5);equal(radius.radius(),3f,"one outlier does not flicker radius");radius.add(50,5);radius.add(Double.NaN,5);equal(radius.radius(),3f,"invalid particle radius ignored");
        var slayerSession=new SlayerSessionRules.Session();
        equal(slayerSession.complete(1000),false,"stale slain scoreboard is not a session kill");
        slayerSession.start();slayerSession.spawn(1000);equal(slayerSession.complete(11000),true,"observed Slayer completion");
        equal(slayerSession.complete(11001),false,"chat and scoreboard cannot count one boss twice");
        equal(slayerSession.averageSeconds(),10d,"timed Slayer fight");
        slayerSession.start();slayerSession.spawn(20000);slayerSession.complete(25000);equal(slayerSession.averageSeconds(),7.5d,"average uses timed fights");
        slayerSession.start();slayerSession.fail();equal(slayerSession.complete(26000),false,"failed Slayer excluded");
        equal(slayerSession.paid(50000,1000),true,"observed quest payment");equal(slayerSession.paid(50000,1100),false,"purse and bank duplicate not charged twice");equal(slayerSession.costs,50000d,"deduplicated quest costs");
        equal(SlayerSessionRules.bankCost("Took 1.9k coins from your bank for auto-slayer..."),1900d,"abbreviated bank quest cost");
        equal(SlayerSessionRules.bankCost("Player: Took 50,000 coins from your bank for auto-slayer..."),null,"player-authored bank claim ignored");
        equal(TooltipScroll.moved(0,-1,200,24),24f,"wheel down moves tooltip up");equal(TooltipScroll.moved(24,1,200,24),0f,"wheel up returns tooltip");equal(TooltipScroll.moved(190,-3,200,24),200f,"tooltip offset bounded");
        method("net/minecraft/gizmos/Gizmos","circle","(Lnet/minecraft/world/phys/Vec3;FLnet/minecraft/gizmos/GizmoStyle;)Lnet/minecraft/gizmos/GizmoProperties;");
        // Read enum names without booting the API's launcher-dependent helpers.
        for(var field:model("tech/thatgravyboat/skyblockapi/api/location/SkyBlockIsland").fields())
            if(field.fieldType().stringValue().equals("Ltech/thatgravyboat/skyblockapi/api/location/SkyBlockIsland;")) {
                String island=field.fieldName().stringValue();
                equal(QuickFish.allowedOnIsland(island),!island.equals("KUUDRA"),"Quick Fish location "+island);
            }
        equal(QuickFish.allowedOnIsland("CRIMSON_ISLE"),true,"Crimson Isle fishing remains available");
        for(String entry:List.of("tick","onSound","useRod","render"))
            call("dev/uns/client/QuickFish",entry,"dev/uns/client/QuickFish","locationAllowed","()Z");
        var chatCoords=new ChatWaypointRules.Coordinates(-123,64,456);
        for(String line:List.of("Party > [MVP++] 3v4s: -123, 64, 456","x: -123, y: 64, z: 456","X=-123 Y=64 Z=456","§b-123 §f64 §b456"))
            equal(ChatWaypointRules.parse(line).orElseThrow(),chatCoords,"coordinate chat formats");
        equal(ChatWaypointRules.parse("-123.2, 64.9, 456.5").orElseThrow(),new ChatWaypointRules.Coordinates(-124,64,456),"negative fractional coordinates floor correctly");
        for(String line:List.of("Version 0.24.55","Purse: 120000 90000 80000","Purse: 1,234,567","You received 1,234,567 coins","30000001, 64, 1","1, 9999, 2","12:30:45","No coordinates here","abc123 64 456"))
            equal(ChatWaypointRules.parse(line).isEmpty(),true,"unrelated/invalid coordinate text rejected");
        var chatBook=new ChatWaypointBook();String offer=chatBook.offer(chatCoords,0);
        equal(chatBook.snapshot(1000).size(),0,"coordinate offer does not auto-create a waypoint");
        equal(chatBook.show(offer,10000),true,"button activates a known offer");
        equal(chatBook.snapshot(69999).size(),1,"waypoint lasts 60 seconds after click");
        equal(chatBook.snapshot(70000).size(),0,"waypoint expires at exactly 60 seconds");
        equal(chatBook.show(offer,80000),true,"button can display a waypoint again");
        equal(chatBook.offer(chatCoords,80001),offer,"same coordinates reuse their offer");
        chatBook.show(offer,90000);equal(chatBook.snapshot(90001).size(),1,"same coordinates do not duplicate markers");
        equal(chatBook.remove(offer),true,"Shift-click dismissal removes a single marker");
        equal(chatBook.snapshot(90002).size(),0,"dismissed marker stays removed");
        chatBook.show(offer,100000);equal(chatBook.clearActive(),1,"clear command removes all current markers");
        equal(chatBook.show("not-a-token",100001),false,"arbitrary command token cannot create a point");
        chatBook.clearWorld();equal(chatBook.show(offer,100002),false,"old-world chat buttons cannot activate");
        String nextOffer=chatBook.offer(chatCoords,100003);equal(nextOffer.equals(offer),false,"offer tokens are not reused after world changes");
        equal(chatBook.show(nextOffer,400003),false,"stale chat offer expires");
        for(int i=0;i<20;i++) {String token=chatBook.offer(new ChatWaypointRules.Coordinates(i,64,i),500000);chatBook.show(token,500000);}
        equal(chatBook.snapshot(500001).size(),16,"active waypoint count bounded");
        equal(chatBook.clearActive(),16,"clear removes every active waypoint");
        for(float w:new float[]{1,-1}) {
            var point=ChatWaypointRules.anchor(320,180,100,100,w);
            equal(point.x()>=0 && point.x()<=320 && point.y()>=0 && point.y()<=180,true,"offscreen guidance remains in viewport");
        }
        equal(ChatWaypointRules.anchor(320,180,Float.NaN,0,1),null,"invalid projection ignored");
        var waypointPrompt=ChatWaypoints.prompt("1",chatCoords);
        equal(waypointPrompt.getString(),"[UNS] Display waypoint [SHOW WAYPOINT]","prefixed waypoint prompt");
        equal(waypointPrompt.getSiblings().get(0).getStyle().isBold(),true,"only UNS prefix and button bold");
        equal(waypointPrompt.getSiblings().get(1).getStyle().isBold(),false,"waypoint body is not bold");
        var waypointButton=waypointPrompt.getSiblings().get(2);
        equal(waypointButton.getStyle().isBold(),true,"show waypoint button bold");
        equal(waypointButton.getStyle().getColor().getValue(),0x5555ff,"show waypoint button blue");
        equal(waypointButton.getStyle().getClickEvent() instanceof net.minecraft.network.chat.ClickEvent.RunCommand,true,"button runs a local waypoint command");
        method("net/minecraft/client/gui/components/ChatComponent","addServerSystemMessage","(Lnet/minecraft/network/chat/Component;)V");
        method("net/minecraft/client/gui/components/ChatComponent","addPlayerMessage","(Lnet/minecraft/network/chat/Component;Lnet/minecraft/network/chat/MessageSignature;Lnet/minecraft/client/multiplayer/chat/GuiMessageTag;)V");
        method("net/minecraft/client/MouseHandler","onButton","(JLnet/minecraft/client/input/MouseButtonInfo;I)V");
        equal(ForagingSessionRules.canonical("LOG:1"),"SPRUCE_LOG","legacy wood identity");
        equal(ForagingSessionRules.canonical("ENCHANTED_FIG_LOG"),"ENCHANTED_FIG_LOG","enchanted wood identity");
        equal(ForagingSessionRules.canonical("GOLDEN_BONZO_HEAD"),"","non-foraging drops excluded");
        var baseline=ForagingSessionRules.combined(java.util.Map.of("LOG",100),java.util.Map.of("OAK_LOG",200));
        equal(baseline.get("OAK_LOG"),300L,"inventory and sacks combined once");
        var transferred=ForagingSessionRules.combined(java.util.Map.of("LOG",50),java.util.Map.of("OAK_LOG",250));
        equal(ForagingSessionRules.changes(baseline,transferred).isEmpty(),true,"inventory-to-sack transfer earns nothing");
        var woodLedger=new ProfitLedger(ForagingSessionRules.ITEMS,ForagingSessionRules::packing);
        // Inventory pickup arrives before the corresponding sack transfer settles.
        var invPickup=ForagingSessionRules.combined(java.util.Map.of("OAK_LOG",110),java.util.Map.of("OAK_LOG",200));
        ForagingSessionRules.changes(baseline,invPickup).forEach((id,d)->woodLedger.change(id,d,0));
        var sackFirst=ForagingSessionRules.combined(java.util.Map.of("OAK_LOG",110),java.util.Map.of("OAK_LOG",210));
        ForagingSessionRules.changes(invPickup,sackFirst).forEach((id,d)->woodLedger.change(id,d,100));
        var inventorySettled=ForagingSessionRules.combined(java.util.Map.of("OAK_LOG",100),java.util.Map.of("OAK_LOG",210));
        ForagingSessionRules.changes(sackFirst,inventorySettled).forEach((id,d)->woodLedger.change(id,d,200));
        woodLedger.settle(2000);
        equal(woodLedger.count("OAK_LOG"),10d,"staggered inventory and sack updates do not duplicate gains");
        equal(ForagingSessionRules.changes(inventorySettled,inventorySettled).isEmpty(),true,"repeated snapshot earns nothing");
        var compactLedger=new ProfitLedger(ForagingSessionRules.ITEMS,ForagingSessionRules::packing);
        compactLedger.change("OAK_LOG",-160,0);compactLedger.change("ENCHANTED_OAK_LOG",1,100);compactLedger.settle(2000);
        equal(compactLedger.count("OAK_LOG"),0d,"compacting old raw wood is not a new gain");
        equal(compactLedger.count("ENCHANTED_OAK_LOG"),0d,"compacted output is not counted twice");
        compactLedger.change("ENCHANTED_OAK_LOG",2,3000);compactLedger.settle(5000);
        equal(compactLedger.count("ENCHANTED_OAK_LOG"),2d,"fresh enchanted sack drops count once");
        equal(compactLedger.count("ENCHANTED_OAK_LOG")*160,320d,"wood count uses raw equivalents");
        var regrowth=new RegrowthTimers();
        regrowth.cut(BlockPos.ZERO,"oak",1000,60000);regrowth.cut(new BlockPos(2,12,2),"oak",1100,60000);
        equal(regrowth.snapshot(1200).size(),1,"one marker per nearby sweep cut");
        equal(regrowth.snapshot(1200).getFirst().readyAt(),61100L,"tree timer follows final cut");
        regrowth.cut(new BlockPos(30,0,30),"oak",1200,60000);
        equal(regrowth.snapshot(1300).size(),2,"distant tree has separate timer");
        equal(regrowth.restored(BlockPos.ZERO)!=null,true,"actual regrowth removes its timer");
        equal(regrowth.snapshot(1300).size(),1,"other tree stays marked");
        equal(regrowth.snapshot(200000).size(),0,"unconfirmed old markers expire");
        for(int i=0;i<200;i++) regrowth.cut(new BlockPos(i*20,0,0),"oak",1000,60000);
        equal(regrowth.snapshot(2000).size(),128,"regrowth memory bounded");regrowth.clear();
        equal(regrowth.snapshot(2000).size(),0,"world reset clears tree markers");
        equal(EquipmentPresetRules.normalize("Mithril Golem"),"MITHRIL_GOLEM","pet names accept spaces");
        equal(EquipmentPresetRules.missing("SORROW_HELMET, SORROW_BOOTS",java.util.Set.of("SORROW_HELMET")),List.of("SORROW_BOOTS"),"only worn missing pieces are reported");
        equal(EquipmentPresetRules.missing("",java.util.Set.of()).isEmpty(),true,"blank preset skips equipment check");
        equal(EquipmentPresetRules.activity("DWARVEN_MINES",""),"Mining","mining activity detected");
        equal(EquipmentPresetRules.activity("CRIMSON_ISLE","Fishing"),"Fishing","fishing overrides island combat");
        equal(EquipmentPresetRules.activity("GALATEA",""),"Foraging","foraging island detected");
        equal(EquipmentPresetRules.activity("THE_CATACOMBS","Fishing"),"Dungeons","dungeon preset takes priority");
        equal(EquipmentPresetRules.activity("THE_BARN",""),"Farming","Barn farming preset");
        equal(EquipmentPresetRules.activity("BACKWATER_BAYOU",""),"Fishing","Bayou fishing preset");
        method("net/minecraft/client/multiplayer/MultiPlayerGameMode","startDestroyBlock","(Lnet/minecraft/core/BlockPos;Lnet/minecraft/core/Direction;)Z");
        method("net/minecraft/client/multiplayer/MultiPlayerGameMode","continueDestroyBlock","(Lnet/minecraft/core/BlockPos;Lnet/minecraft/core/Direction;)Z");
        method("net/minecraft/client/multiplayer/MultiPlayerGameMode","destroyBlock","(Lnet/minecraft/core/BlockPos;)Z");
        method("net/minecraft/client/multiplayer/ClientLevel","setServerVerifiedBlockState","(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;I)V");
        equal(SweepPreviewRules.stat(List.of("§aSweep: §f∮1,055")),1055d,"formatted Sweep stat");
        equal(SweepPreviewRules.stat(List.of("Sweep: 7.5")),7.5d,"fractional Sweep stat");
        equal(SweepPreviewRules.stat(List.of("Mining Spread: 100","Sweep: unavailable")),-1d,"missing Sweep does not invent a stat");
        int[][] thresholds={{7,9,11,16,21,26,34,42,50,62,74,86,102,118,134,154,174,194,214,234},
            {50,55,60,75,90,105,130,155,180,230,280,330,405,480,555,655,755,855,955,1055},
            {150,160,170,200,230,260,320,380,440,540,640,740,890,1040,1190,1390,1590,1790,1990,2190}};
        var woods=new SweepPreviewRules.Wood[]{SweepPreviewRules.Wood.FIG,SweepPreviewRules.Wood.MANGROVE,SweepPreviewRules.Wood.HELIX};
        for(int type=0;type<3;type++) for(int level=0;level<20;level++) {
            equal(SweepPreviewRules.limit(thresholds[type][level],woods[type]),level+1,"Sweep threshold exact");
            equal(SweepPreviewRules.limit(thresholds[type][level]-.5,woods[type]),level,"Sweep below threshold");
        }
        equal(SweepPreviewRules.limit(1000,SweepPreviewRules.Wood.BASIC),36,"basic-tree cap");
        equal(SweepPreviewRules.limit(-1,SweepPreviewRules.Wood.BASIC),0,"unknown stat hides preview");
        var logs=new java.util.HashSet<BlockPos>(List.of(BlockPos.ZERO,new BlockPos(1,1,1),new BlockPos(2,2,2),new BlockPos(10,10,10)));
        equal(SweepPreviewRules.connected(BlockPos.ZERO,36,logs::contains).size(),3,"diagonal connected logs only");
        equal(SweepPreviewRules.connected(BlockPos.ZERO,2,logs::contains).size(),2,"Sweep log count cap");
        logs.remove(new BlockPos(1,1,1));
        equal(SweepPreviewRules.connected(BlockPos.ZERO,36,logs::contains).size(),1,"broken connection disappears");
        equal(SweepPreviewRules.connected(new BlockPos(5,5,5),36,logs::contains).size(),0,"non-log target hidden");
        equal(SweepOverlay.family(Blocks.STRIPPED_SPRUCE_LOG.defaultBlockState(),"GALATEA"),"fig","Galatea fig wood");
        equal(SweepOverlay.family(Blocks.MANGROVE_LOG.defaultBlockState(),"GALATEA"),"mangrove","Galatea mangrove wood");
        equal(SweepOverlay.family(Blocks.OAK_LOG.defaultBlockState(),"GALATEA"),"","Galatea excludes basic wood");
        equal(SweepOverlay.family(Blocks.STRIPPED_BIRCH_LOG.defaultBlockState(),"TORRHUS_CANYON"),"helix-birch","Helix birch family");
        equal(SweepOverlay.family(Blocks.STRIPPED_MANGROVE_LOG.defaultBlockState(),"TORRHUS_CANYON"),"helix-mangrove","Helix colors stay separate");
        equal(SweepOverlay.family(Blocks.BIRCH_LOG.defaultBlockState(),"HUB"),"","Hub excludes decorative birch");
        equal(SweepOverlay.family(Blocks.OAK_LOG.defaultBlockState(),"HUB"),"log","Hub oak eligible");
        // The isolated JVM has no launcher-provided config path. Keep test state
        // under build/ rather than reading or writing the player's real settings.
        var config=java.nio.file.Path.of("client-extras-test-config").toAbsolutePath();java.nio.file.Files.createDirectories(config);
        var loader=net.fabricmc.loader.api.FabricLoader.getInstance();
        var configField=loader.getClass().getDeclaredField("configDir");configField.setAccessible(true);configField.set(loader,config);
        equal(CommandKeybinds.pressed(false,true,true),true,"key press triggers once");
        equal(CommandKeybinds.pressed(true,true,true),false,"held-key repeats do not run more commands");
        equal(CommandKeybinds.pressed(false,true,false),true,"quick tap between ticks still fires");
        equal(CommandKeybinds.pressed(true,false,false),false,"release does not execute a command");
        equal(CommandKeybinds.pressed(false,false,false),false,"idle does not execute a command");
        call("dev/uns/client/UnsScreen","dialogRows","dev/uns/client/UnsScreen","shortcutRows","(Ljava/util/List;)V");
        call("dev/uns/client/UnsScreen","dialogRows","dev/uns/client/UnsScreen","etherwarpRows","(Ljava/util/List;)V");
        call("dev/uns/client/CommandKeybinds","saveKey","dev/uns/client/UnsClient$Stats","save","()V");
        UnsClient.STATS.setTextOption("commandBind.0.key","key.keyboard.g");
        UnsClient.STATS.setTextOption("commandBind.1.key","key.mouse.4");
        UnsClient.STATS.setTextOption("shortcut.0.message","/warp forge");
        UnsClient.STATS.setTextOption("shortcut.1.message","/uns items");
        UnsClient.STATS.setOption("shortcutCount",2);
        var keyboard=CommandKeybinds.binding(0);var mouse=CommandKeybinds.binding(1);
        net.minecraft.client.KeyMapping.click(com.mojang.blaze3d.platform.InputConstants.getKey("key.keyboard.g"));
        equal(keyboard.consumeClick(),true,"saved keyboard binding registered in native input map");
        equal(keyboard.consumeClick(),false,"native key press consumed once");
        net.minecraft.client.KeyMapping.click(com.mojang.blaze3d.platform.InputConstants.getKey("key.mouse.4"));
        equal(mouse.consumeClick(),true,"saved mouse binding registered in native input map");
        CommandKeybinds.remove(0);
        equal(CommandKeybinds.count(),1,"entry removed");
        equal(CommandKeybinds.command(0),"/uns items","command moves with its key after deletion");
        var remaining=CommandKeybinds.binding(0);
        net.minecraft.client.KeyMapping.click(com.mojang.blaze3d.platform.InputConstants.getKey("key.mouse.4"));
        equal(remaining.consumeClick(),true,"key preserved after deleting an earlier entry");
        equal(keyboard.isUnbound(),true,"removed keyboard binding no longer runs");
        equal(RareDropTitle.total(2000,2),4000d,"title price uses total quantity");
        equal(RareDropTitle.total(0,2),null,"unavailable zero quote does not look like a real price");
        equal(RareDropTitle.total(Double.NaN,1),null,"invalid quotes rejected");
        equal(RareDropTitle.total(Double.MAX_VALUE,2),null,"overflowing quote rejected");
        equal(RareDropTitle.priceCaption(4000d),"(4,000 coins)","price is enclosed in parentheses");
        equal(RareDropTitle.priceCaption(null),"(Price unavailable)","missing prices remain explicit");
        var ray=new EtherwarpRaycastContext(Vec3.ZERO,new Vec3(1,0,0),ClipContext.Block.OUTLINE,ClipContext.Fluid.ANY,net.minecraft.world.phys.shapes.CollisionContext.empty());
        for(var block:List.of(Blocks.AIR,Blocks.LADDER,Blocks.PLAYER_HEAD,Blocks.FLOWER_POT)) equal(ray.getBlockShape(block.defaultBlockState(),EmptyBlockGetter.INSTANCE,BlockPos.ZERO).isEmpty(),true,"NoFrills ignored ray block "+block.getDescriptionId());
        for(var block:List.of(Blocks.STONE,Blocks.SNOW,Blocks.OAK_SIGN,Blocks.STONE_PRESSURE_PLATE)) equal(ray.getBlockShape(block.defaultBlockState(),EmptyBlockGetter.INSTANCE,BlockPos.ZERO).bounds().equals(new net.minecraft.world.phys.AABB(BlockPos.ZERO)),true,"NoFrills full-block ray shape "+block.getDescriptionId());
        equal(ray.getFluidShape(Blocks.WATER.defaultBlockState().getFluidState(),EmptyBlockGetter.INSTANCE,BlockPos.ZERO).isEmpty(),true,"ray ignores fluid shapes");
        System.out.println("Client extras verification: "+checks+" checks passed.");
    }
}
