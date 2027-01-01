package dev.uns.client;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import java.io.*;
import java.nio.file.*;
import java.time.LocalDate;
import java.util.*;

public final class UnsClient implements ClientModInitializer {
    public static KeyMapping openKey, autoClickKey, freelookKey, itemSearchKey, zoomKey, chatPeekKey, farmerKey, redSandKey, dianaWarpKey, dianaShareKey, slotSwapKey, peekRoomsKey, mouseLockKey;
    public static final Stats STATS = new Stats();
    private static boolean openRequested;
    private static boolean itemSearchRequested;
    private static boolean joinCheckPending;
    private static boolean joinMessagePending;
    private static boolean hypixelJoinAnnounced;
    private static long disconnectedAt;
    private static final org.slf4j.Logger LOGGER = org.slf4j.LoggerFactory.getLogger("Uns");

    @Override public void onInitializeClient() {
        tech.thatgravyboat.skyblockapi.api.SkyBlockAPI.getEventBus().register(new StatusUpdates());
        net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback.EVENT.register(
            (stack,context,flag,lines)->DrillLoreCleanup.modify(stack,lines));
        net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback.EVENT.register(
            (stack,context,flag,lines)->EnchantDescriptionHider.modify(stack,lines));
        net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback.EVENT.register(
            (stack,context,flag,lines)->HotmHelper.tooltip(stack,lines));
        net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback.EVENT.register(
            (stack,context,flag,lines)->ItemInfoTooltips.modify(stack,lines));
        net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback.EVENT.register(
            (stack,context,flag,lines)->GlowingEnchants.modify(stack,lines));
        SackValueHud.init();
        CraftHelper.init();
        ItemSearchChests.init();
        InventoryTerminalButton.init();
        InventorySearch.init();
        StorageRenamer.init();
        TreasureChestSolver.init();
        MetalDetectorSolver.init();
        MiningAreaOverlays.init();
        SweepOverlay.init();
        TreeRegrowth.init();
        EquipmentReminders.init();
        ForagingTracker.init();
        ChatWaypoints.init();
        SlayerSessionSummary.init();
        FishingHotspots.init();
        RescueSolver.init();
        Navigation.init();
        VanquisherTracker.init();
        PlayerProfileViewer.init();
        ClientTickEvents.END_CLIENT_TICK.register(LoadingTroll::tick);
        LtrClient.init();
        ForgeRelaySync.init();
        EtherwarpOverlay.init();
        CommandKeybinds.init();
        dev.uns.client.kuudra.KuudraRuntime.init();
        ForgeAlerts.init();
        EntityGlow.init();
        net.minecraft.client.renderer.RenderPipelines.register(CustomFontAtlases.SMOOTH_TEXT);
        var category = KeyMapping.Category.register(Identifier.fromNamespaceAndPath("uns", "general"));
        openKey = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.uns.open_gui", InputConstants.UNKNOWN.getValue(), category));
        autoClickKey = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.uns.auto_click", InputConstants.UNKNOWN.getValue(), category));
        farmerKey = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.uns.programmable_farmer", InputConstants.UNKNOWN.getValue(), category));
        redSandKey = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.uns.red_sand_farmer", InputConstants.UNKNOWN.getValue(), category));
        slotSwapKey = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.uns.slot_swap",InputConstants.UNKNOWN.getValue(),category));
        peekRoomsKey=KeyMappingHelper.registerKeyMapping(new KeyMapping("key.uns.peek_rooms",InputConstants.UNKNOWN.getValue(),category));
        dianaWarpKey = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.uns.diana_warp",InputConstants.UNKNOWN.getValue(),category));
        dianaShareKey = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.uns.diana_share",InputConstants.KEY_Y,category));
        freelookKey = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.uns.freelook", InputConstants.UNKNOWN.getValue(), category));
        itemSearchKey = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.uns.item_search", InputConstants.UNKNOWN.getValue(), category));
        zoomKey=KeyMappingHelper.registerKeyMapping(new KeyMapping("key.uns.zoom",InputConstants.KEY_C,category));
        chatPeekKey=KeyMappingHelper.registerKeyMapping(new KeyMapping("key.uns.chat_peek",InputConstants.UNKNOWN.getValue(),category));
        mouseLockKey=KeyMappingHelper.registerKeyMapping(new KeyMapping("key.uns.mouse_lock",InputConstants.UNKNOWN.getValue(),category));
        STATS.load();
        STATS.starts++;
        STATS.save();
        net.fabricmc.fabric.api.event.player.UseItemCallback.EVENT.register((player,world,hand)->{
            if(player==Minecraft.getInstance().player)
                AbilityCooldownHud.itemUsed(player.getItemInHand(hand));
            return net.minecraft.world.InteractionResult.PASS;
        });
        ClientCommandRegistrationCallback.EVENT.register((dispatcher, access) -> {
            var root=ClientCommands.literal("uns").executes(context -> {
                // Chat closes itself after dispatching a command. Open on the next tick.
                openRequested = true;
                LOGGER.info("/uns requested");
                return 1;
            });
            root.then(dev.uns.client.dungeon.RoomCommands.command());
            root.then(PlayerProfileViewer.command());
            root.then(Navigation.command());
            root.then(ClientCommands.literal("rp").executes(context->dev.uns.client.dungeon.DungeonParty.reparty()));
            var itemSearch=ClientCommands.literal("me").executes(context->{requestItemSearch();return 1;});
            var slayers=ClientCommands.literal("slayers");
            root.then(ClientCommands.literal("drops").executes(context->{Minecraft.getInstance().gui.setScreen(new RareDropLogScreen(null));return 1;}));
            root.then(ClientCommands.literal("glow").executes(context->PlayerGlow.list())
                .then(ClientCommands.literal("add").then(ClientCommands.argument("name",com.mojang.brigadier.arguments.StringArgumentType.word())
                    .suggests((context,builder)->net.minecraft.commands.SharedSuggestionProvider.suggest(
                        Minecraft.getInstance().getConnection()==null?java.util.List.<String>of():Minecraft.getInstance().getConnection().getOnlinePlayers().stream().map(p->p.getProfile().name()).toList(),builder))
                    .executes(context->PlayerGlow.add(context.getArgument("name",String.class)))))
                .then(ClientCommands.literal("remove").then(ClientCommands.argument("name",com.mojang.brigadier.arguments.StringArgumentType.word())
                    .suggests((context,builder)->net.minecraft.commands.SharedSuggestionProvider.suggest(PlayerGlow.names(),builder))
                    .executes(context->PlayerGlow.remove(context.getArgument("name",String.class))))));
            var items=ClientCommands.literal("items").executes(context->{
                requestItemSearch();
                return 1;
            });
            for(String name:new String[]{"revenant","tarantula","sven","voidgloom","demonlord","vampire"})
                slayers.then(ClientCommands.literal(name).executes(context->Slayers.sendBest(name)));
            var update=ClientCommands.literal("update").then(ClientCommands.literal("test").executes(context->{
                var player=Minecraft.getInstance().player;
                if(player!=null) player.sendSystemMessage(ChatMessages.message("Tested"));
                return 1;
            }));
            var version=ClientCommands.literal("ver").executes(context->{
                var player=Minecraft.getInstance().player;
                if(player!=null) {
                    String current=net.fabricmc.loader.api.FabricLoader.getInstance().getModContainer("uns")
                        .map(mod->mod.getMetadata().getVersion().getFriendlyString()).orElse("unknown");
                    player.sendSystemMessage(ChatMessages.prefix()
                        .append(Component.literal("Version: ").withStyle(ChatFormatting.GREEN))
                        .append(Component.literal(current).withStyle(ChatFormatting.WHITE)));
                }
                return 1;
            });
            var larp=ClientCommands.literal("larp").executes(context->1).then(ClientCommands.argument("text",
                com.mojang.brigadier.arguments.StringArgumentType.greedyString()).executes(context->{
                    String text=context.getArgument("text",String.class);
                    context.getSource().sendFeedback(Component.literal(text+" <--- You larped this"));
                    return 1;
                }));
            larp.then(ClientCommands.literal("forge").executes(context->ForgeTimerHud.sendList()));
            root.then(ClientCommands.literal("forge").executes(context->ForgeTimerHud.sendList())
                .then(ClientCommands.literal("pair").executes(context->ForgeRelaySync.pair()))
                .then(ClientCommands.literal("re-pair").executes(context->ForgeRelaySync.pair()))
                .then(ClientCommands.literal("unlink").executes(context->ForgeRelaySync.unlink())));
            dispatcher.register(larp);
            dispatcher.register(ClientCommands.literal("i").executes(context->{requestItemSearch();return 1;}));
            var ignore=ClientCommands.literal("ignore").then(ClientCommands.literal("forge")
                .executes(context->ForgeAlerts.ignoreWarning()));
            dispatcher.register(root.then(slayers).then(update).then(version).then(larp).then(items).then(itemSearch).then(ignore));
        });
        ClientPlayConnectionEvents.JOIN.register((handler,sender,client)->{
            AutoJoinSkyblock.connected();
            ItemCollectionLog.reset();
            QuickFish.reset(client);
            ForgeAlerts.connectionChanged();
            joinCheckPending=true;
            disconnectedAt=0;
        });
        ClientPlayConnectionEvents.DISCONNECT.register((handler,client)->{
            AutoJoinSkyblock.reset();
            ItemCollectionLog.reset();
            ProfitTracker.reset();
            Diana.reset(true);
            DianaTracker.disconnect();
            dev.uns.client.dungeon.DungeonManager.reset();
            FarmerSafety.interrupt("Disconnected");
            PictureInPicture.interrupt();
            QuickFish.reset(client);
            PartyAssist.cancel();
            ForgeAlerts.connectionChanged();
            joinCheckPending=false;
            if(hypixelJoinAnnounced) disconnectedAt=System.currentTimeMillis();
        });
        ClientTickEvents.START_CLIENT_TICK.register(ProgrammableFarmer::tick);
        RedSandFarmer.init();
        Diana.init();
        dev.uns.client.dungeon.DungeonManager.init();
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            long now=System.currentTimeMillis();
            if(joinCheckPending && client.player!=null) {
                joinCheckPending=false;
                var server=client.getCurrentServer();
                if(server!=null && isHypixelAddress(server.ip)) {
                    if(!hypixelJoinAnnounced) joinMessagePending=true;
                    hypixelJoinAnnounced=true;
                    disconnectedAt=0;
                } else {
                    hypixelJoinAnnounced=false;
                    joinMessagePending=false;
                    disconnectedAt=0;
                }
            }
            if(disconnectedAt>0 && client.getConnection()==null && now-disconnectedAt>=30_000) {
                hypixelJoinAnnounced=false;
                joinMessagePending=false;
                disconnectedAt=0;
            }
            if(joinMessagePending && client.player!=null) {
                joinMessagePending=false;
                client.player.sendSystemMessage(ChatMessages.divider());
                client.player.sendSystemMessage(ChatMessages.prefix()
                    .append(Component.literal("Mod has been loaded. To configure it use ").withStyle(ChatFormatting.WHITE))
                    .append(Component.literal("/uns").withStyle(ChatFormatting.RED)));
                client.player.sendSystemMessage(ChatMessages.divider());
            }
            if (openRequested) {
                openRequested = false;
                open();
            }
            while (openKey.consumeClick()) if (client.gui.screen() == null) openRequested=true;
            while(itemSearchKey.consumeClick()) if(client.gui.screen()==null && STATS.flag("itemSearch",true)) itemSearchRequested=true;
            if(itemSearchRequested) {
                itemSearchRequested=false;
                if(client.player!=null && SkyblockContext.onSkyblock(client)) client.gui.setScreen(new ItemSearchScreen(null));
            }
            STATS.tick(client);
            AutoJoinSkyblock.tick(client);
            ItemCollectionLog.tick(client);
            DungeonTools.tick();
            ItemSearchChests.tick(client);
            PartyAssist.tick(client);
            SkillTracker.tick();
            VisualFeatures.tick(client);
            MouseLock.tick(client);
            AbilityCooldownHud.tick(client);
            EventAlerts.tick(client);
            DrillFuelAlerts.tick(client);
            ForgeAlerts.tick(client);
            FireSaleAlerts.tick(client);
            Slayers.tick(client);
            EntityGlow.tick(client);
            CommissionMarkers.tick(client);
            MiningFeatures.tick(client);
            MetalDetectorSolver.tick(client);
            PetDisplay.tick(client);
            ProfitTracker.tick(client);
            Diana.tick(client);
            QuickFish.tick(client);
            TreasureChestSolver.tick(client);
            CrystalSharing.tick(client);
            AutoClicker.tick(client);
            Freelook.tick();
            Zoom.tick();
        });
        net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents.GAME.register(
            (message,overlay) -> {
                if(!overlay) PartyAssist.gameMessage(message.getString());
                if(ActualGameChat.isPlayerMessage(message.getString())) return;
                if(!overlay) SupercraftSackGrab.chat(message.getString());
                if(!overlay) SecretStuff.chat(message.getString());
                if(!overlay) SlayerSessionSummary.chat(message.getString());
                if(!overlay) VanquisherTracker.chat(message.getString());
                if(!overlay) RescueSolver.chat(message.getString());
                if(!overlay) SackNotifications.chat(message);
                if(!overlay) AbilityCooldownHud.chat(message.getString());
                if(overlay) {SkillTracker.actionBar(message.getString());Slayers.actionBar(message.getString());}
                else {MiningFeatures.chat(message.getString());MetalDetectorSolver.chat(message.getString());TreasureChestSolver.chat(message.getString());Slayers.chat(message.getString());DropAlerts.chat(message,false);CommissionMarkers.chat(message.getString());}
                if(!overlay && Slayers.isMiniBossChat(message) && Minecraft.getInstance().player!=null)
                    Minecraft.getInstance().player.sendSystemMessage(ChatMessages.divider());
            });
        net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents.ALLOW_GAME.register((message,overlay)->{
            if(overlay) {VisualFeatures.actionBar(message.getString());MetalDetectorSolver.actionBar(message.getString());}
            if(!overlay && !Diana.chat(message.getString())) return false;
            boolean allowed=Slayers.allowChat(message,overlay);
            if(allowed && !ActualGameChat.isPlayerMessage(message.getString())) {
                ActualGameChat.record(message.getString());
                if(!overlay) AbilityReady.chat(message.getString());
            }
            if(!overlay && allowed && Slayers.isMiniBossChat(message) && Minecraft.getInstance().player!=null)
                Minecraft.getInstance().player.sendSystemMessage(ChatMessages.divider());
            return allowed;
        });
        net.fabricmc.fabric.api.client.screen.v1.ScreenEvents.AFTER_INIT.register((client,screen,width,height)->{
            FarmerSafety.interrupt("Menu opened");
            PictureInPicture.interrupt();
            CopyMessage.install(screen);
            SlotSwapping.install(screen);
            CommissionMarkers.screenOpened(client,screen);
        });
        net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry.replaceElement(
            net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements.ARMOR_BAR,
            original -> (g,d) -> { if(!VisualFeatures.bars()) original.extractRenderState(g,d); });
        net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry.replaceElement(
            net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements.HEALTH_BAR,
            original -> (g,d) -> { if(!VisualFeatures.bars()) original.extractRenderState(g,d); });
        net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry.replaceElement(
            net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements.FOOD_BAR,
            original -> (g,d) -> { if(!VisualFeatures.bars()) original.extractRenderState(g,d); });
        net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry.attachElementAfter(
            net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements.HOTBAR,
            Identifier.fromNamespaceAndPath("uns","status_bars"),VisualFeatures::renderBars);
        net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry.addLast(
            Identifier.fromNamespaceAndPath("uns","commission_markers"),CommissionMarkers::render);
        net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry.addLast(
            Identifier.fromNamespaceAndPath("uns","mining_features"),MiningFeatures::render);
        net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry.addLast(
            Identifier.fromNamespaceAndPath("uns","metal_detector_solver"),MetalDetectorSolver::render);
        net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry.addLast(
            Identifier.fromNamespaceAndPath("uns","item_search_chest"),ItemSearchChests::render);
        net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry.attachElementBefore(
            net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements.HOTBAR,
            Identifier.fromNamespaceAndPath("uns","ability_ready"),AbilityReady::render);
        net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry.addLast(
            Identifier.fromNamespaceAndPath("uns","ability_cooldowns"),AbilityCooldownHud::render);
        net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry.attachElementBefore(
            net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements.HOTBAR,
            Identifier.fromNamespaceAndPath("uns","completed_commission"),CompletedCommission::render);
        net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry.addLast(
            Identifier.fromNamespaceAndPath("uns","slayers"),Slayers::render);
        net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry.addLast(
            Identifier.fromNamespaceAndPath("uns","drop_alerts"),DropAlerts::render);
        net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry.addLast(
            Identifier.fromNamespaceAndPath("uns","fishing_timer"),FishingTimer::render);
        net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry.addLast(
            Identifier.fromNamespaceAndPath("uns","treasure_chest_solver"),TreasureChestSolver::render);
        net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry.addLast(
            Identifier.fromNamespaceAndPath("uns","pet_display"),PetDisplay::render);
        net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry.addLast(
            Identifier.fromNamespaceAndPath("uns","custom_profit_tracker"),ProfitTracker::render);
        net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry.addLast(
            Identifier.fromNamespaceAndPath("uns","foraging_tracker"),ForagingTracker::render);
        net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry.addLast(
            Identifier.fromNamespaceAndPath("uns","slayer_session"),SlayerSessionSummary::render);
        net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry.addLast(
            Identifier.fromNamespaceAndPath("uns","vanquisher_tracker"),VanquisherTracker::render);
        net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry.addLast(
            Identifier.fromNamespaceAndPath("uns","item_collection_log"),ItemCollectionLog::render);
        net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry.addLast(
            Identifier.fromNamespaceAndPath("uns","quick_fish"),QuickFish::render);
        net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry.addLast(
            Identifier.fromNamespaceAndPath("uns","forge_data_warning"),ForgeAlerts::renderWarning);
        net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry.addLast(
            Identifier.fromNamespaceAndPath("uns","forge_timer"),ForgeTimerHud::render);
        net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry.addLast(
            Identifier.fromNamespaceAndPath("uns","forge_notifications"),ForgeNotifications::render);
        Runtime.getRuntime().addShutdownHook(new Thread(()->{
            STATS.save();SkillTracker.saveDebug();
        },"Uns settings save"));
    }

    private static void requestItemSearch() {
        if(STATS.flag("itemSearch",true)) itemSearchRequested=true;
    }

    static boolean isHypixelAddress(String address) {
        String host=address.toLowerCase(Locale.ROOT).split(":")[0];
        return host.equals("hypixel.net") || host.endsWith(".hypixel.net");
    }

    public static void open() {
        var client = Minecraft.getInstance();
        client.gui.setScreen(new UnsScreen());
        LOGGER.info("Uns GUI opened");
    }

    public static final class Stats {
        private final Path file = net.fabricmc.loader.api.FabricLoader.getInstance().getConfigDir().resolve("uns.properties");
        private final Properties data = new Properties();
        public long starts, seconds;
        public boolean trackLocations = true;
        public boolean commissionMarkers;
        public boolean autoClickEnabled() { return Boolean.parseBoolean(data.getProperty("autoClickEnabled","false")); }
        void resetDungeonOption(String path) {
            data.remove("visual.dungeons."+path);
            data.remove("text.dungeons."+path);
        }
        void resetDianaOptions() {
            data.keySet().removeIf(k->k.toString().startsWith("visual.diana.") || k.toString().startsWith("text.diana."));
        }
        void syncDianaTracker(String tracker) {
            for(String group:List.of("visual.diana.","text.diana.")) {
                String target=group+tracker+".",source=group+"universal.";
                for(String key:List.of("mode","uptime","onlySession","afk","source","search","recent","exclude","table",
                        "limit","hourly","hideValue","inventory","chat","minChat","title","minTitle","order")) {
                    String value=data.getProperty(source+key);
                    if(value==null) data.remove(target+key);
                    else data.setProperty(target+key,value);
                }
            }
        }
        public boolean flag(String key,boolean fallback) { return Boolean.parseBoolean(data.getProperty("visual."+key,""+fallback)); }
        public void setFlag(String key,boolean value) { data.setProperty("visual."+key,""+value); }
        public int option(String key,int fallback,int count) {
            if(count<=0) return fallback;
            try { return Math.floorMod(Integer.parseInt(data.getProperty("visual."+key,""+fallback)),count); }
            catch(NumberFormatException ex) { return fallback; }
        }
        public void setOption(String key,int value) { data.setProperty("visual."+key,""+value); }
        public String textOption(String key,String fallback) { return data.getProperty("text."+key,fallback); }
        public void setTextOption(String key,String value) { data.setProperty("text."+key,value); }
        public void toggleAutoClick() { data.setProperty("autoClickEnabled",""+!autoClickEnabled()); }
        public boolean emissariesOnlyDone() { return Boolean.parseBoolean(data.getProperty("emissariesOnlyDone","false")); }
        public void setEmissariesOnlyDone(boolean value) { data.setProperty("emissariesOnlyDone",""+value); }
        public boolean crystalSharing() { return true; }
        public int clickRate() {
            try { return Math.max(1,Math.min(10,Integer.parseInt(data.getProperty("clickRate","10")))); }
            catch(NumberFormatException ex) { return 10; }
        }
        public void setClickRate(int cps) { data.setProperty("clickRate",""+Math.max(1,Math.min(10,cps))); }
        public static final String[] EXTRA={"emissaries","fetchur","puzzler","commissionHud","powderHud","hollowsMap"};
        public boolean extra(int index) { return Boolean.parseBoolean(data.getProperty(EXTRA[index],"false")); }
        public void toggleExtra(int index) { data.setProperty(EXTRA[index],Boolean.toString(!extra(index))); }
        public int hudAnchor(int index) {
            try { return Math.floorMod(Integer.parseInt(data.getProperty("hudAnchor."+index,""+index)),4); }
            catch(NumberFormatException ex) { return index%4; }
        }
        public void cycleHudAnchor(int index) { data.setProperty("hudAnchor."+index,""+((hudAnchor(index)+1)%4)); }
        public float hudPosition(int index,boolean horizontal) {
            try { return Math.max(0,Math.min(1,Float.parseFloat(data.getProperty("hudPos."+index+(horizontal?".x":".y"),"-1")))); }
            catch(NumberFormatException ex) { return -1; }
        }
        public boolean hasHudPosition(int index) { return data.containsKey("hudPos."+index+".x") && data.containsKey("hudPos."+index+".y"); }
        public void setHudPosition(int index,float x,float y) {
            data.setProperty("hudPos."+index+".x",""+Math.max(0,Math.min(1,x)));
            data.setProperty("hudPos."+index+".y",""+Math.max(0,Math.min(1,y)));
        }
        public float hudScale(int index) {
            try { return clampHudScale(index,Float.parseFloat(data.getProperty("hudScale."+index,"1"))); }
            catch(NumberFormatException ex) { return 1; }
        }
        private float clampHudScale(int index,float scale) {
            return index==10?Math.clamp(scale,1f,3f):Math.clamp(scale,.5f,index==6?2.5f:2f);
        }
        public void setHudScale(int index,float scale) { data.setProperty("hudScale."+index,""+clampHudScale(index,scale)); }
        public void resetHudPositions() {
            resetHudPositions(0,HudEditorScreen.slotCount());
        }
        public void resetHudPositions(int first,int end) {
            for(int i=first;i<end;i++) {data.remove("hudPos."+i+".x");data.remove("hudPos."+i+".y");data.remove("hudAnchor."+i);data.remove("hudScale."+i);}
        }
        private long lastTick = System.nanoTime(), pending;
        private int dirtySeconds;
        private boolean inWorld;

        private long number(String key) {
            try { return Math.max(0, Long.parseLong(data.getProperty(key, "0"))); }
            catch (NumberFormatException ex) { return 0; }
        }
        public synchronized double skillXp(LocalDate date,String skill) {
            try {return Math.max(0,Double.parseDouble(data.getProperty("skill."+date+"."+skill,"0")));}
            catch(NumberFormatException ex) {return 0;}
        }
        public synchronized void addSkillXp(LocalDate date,String skill,double amount) {
            data.setProperty("skill."+date+"."+skill,Double.toString(skillXp(date,skill)+amount));
        }
        public synchronized double allSkillXp(String skill) {
            double sum=0;
            for(String key:data.stringPropertyNames()) if(key.startsWith("skill.") && key.endsWith("."+skill)) {
                try {sum+=Double.parseDouble(data.getProperty(key));} catch(NumberFormatException ignored) {}
            }
            return sum;
        }
        private void migrateDungeonModules() {
            // Freeze the old effective switches once. Later toggles must be independent.
            if(flag("dungeons.splitMapModules",false)) return;
            boolean all=flag("dungeons",false);
            boolean map=flag("dungeons.group.66",all), mobs=flag("dungeons.group.69",all);
            boolean party=flag("dungeons.group.72",all), extras=flag("dungeons.group.74",all);
            setFlag("dungeons.group."+DungeonTools.INFO,map && flag("dungeons.dungeonInfo",true));
            setFlag("dungeons.group."+DungeonTools.DOORS,map && flag("dungeons.doorHighlight.enableDoorHighlight",true));
            setFlag("dungeons.group."+DungeonTools.RADAR,mobs && flag("dungeons.radar",false));
            setFlag("dungeons.group."+DungeonTools.STAR_BOXES,mobs && flag("dungeons.starredMobBoundingBoxes",false));
            setFlag("dungeons.group."+DungeonTools.MIMIC,flag("dungeons.group.70",all) && flag("dungeons.scanMimic",true));
            setFlag("dungeons.group."+DungeonTools.PARTY_STATS,map || party && flag("dungeons.showPlayerPerformances",false));
            setFlag("dungeons.group."+DungeonTools.HISTORY,extras && flag("dungeons.logDungeons",false));
            setFlag("dungeons.group."+DungeonTools.ROOM_EDITOR,!textOption("dungeons.customRooms","[]").equals("[]") ||
                extras && (flag("dungeons.autoFetchRooms",false) || flag("dungeons.notifyMapUpdates",false)));
            int color=option("dungeons.starColor",1,VisualFeatures.PALETTE.length);
            setOption("dungeons.radarColor",color);
            setOption("dungeons.boxColor",color);
            setFlag("dungeons.splitMapModules",true);
        }
        public void load() {
            boolean existingConfig=Files.exists(file);
            if (existingConfig) try (var in = Files.newInputStream(file)) { data.load(in); }
            catch (IOException ignored) { }
            migrateDungeonModules();
            // Existing installs without a saved choice used the client font by default.
            // Save that choice, while fresh installs start with Minecraft's font.
            if(!data.containsKey("visual.hudFont"))
                data.setProperty("visual.hudFont",existingConfig?"0":"1");
            data.remove("visual.ghosts");
            data.remove("visual.ghostColor");
            if (!data.containsKey("visual.themePaletteV2")) {
                if ("0".equals(data.getProperty("visual.uiTheme")))
                    data.setProperty("visual.uiTheme",Integer.toString(Ui.DEFAULT_THEME));
                data.setProperty("visual.themePaletteV2","true");
            }
            if (!data.containsKey("visual.roseUiV3")) {
                migrateColorDefault("commissionMarkerColor",3);
                migrateColorDefault("emissaryMarkerColor",3);
                migrateColorDefault("commissionHudColor",1);
                migrateColorDefault("powderHudColor",4);
                migrateColorDefault("abilityColor",1);
                migrateColorDefault("cooldownHudColor",4);
                migrateColorDefault("healthColor",2);
                migrateColorDefault("manaColor",4);
                migrateColorDefault("entityColor",0);
                migrateColorDefault("slayerColor",1);
                data.setProperty("visual.roseUiV3","true");
            }
            if (!data.containsKey("visual.statusBarsV4")) {
                if("7".equals(data.getProperty("visual.healthColor")))
                    data.setProperty("visual.healthColor","2");
                if("7".equals(data.getProperty("visual.manaColor")))
                    data.setProperty("visual.manaColor","4");
                data.setProperty("visual.statusBarsV4","true");
            }
            if (!data.containsKey("visual.eventReminderSwitchesV1")) {
                String[] keys={"eventReminderAtStart","eventReminder1Min","eventReminder5Min","eventReminder10Min"};
                int selected=option("eventReminder",2,keys.length);
                for(int i=0;i<keys.length;i++)
                    data.setProperty("visual."+keys[i],Boolean.toString(i==selected));
                data.setProperty("visual.eventReminderSwitchesV1","true");
            }
            if (!data.containsKey("visual.abilityOutputV1")) {
                if(!data.containsKey("visual.abilityTitle"))
                    data.setProperty("visual.abilityTitle",Boolean.toString(
                        !Boolean.parseBoolean(data.getProperty("visual.abilityCard","false"))));
                data.setProperty("visual.abilityOutputV1","true");
            }
            if (!data.containsKey("visual.slayerHudScaleV1")) {
                data.setProperty("hudScale.8","1");
                data.setProperty("hudScale.9","1");
                data.setProperty("visual.slayerHudScaleV1","true");
            }
            starts = number("starts"); seconds = number("seconds");
            data.remove("trackPlaytime");
            trackLocations = Boolean.parseBoolean(data.getProperty("trackLocations", "true"));
            commissionMarkers = Boolean.parseBoolean(data.getProperty("commissionMarkers", "false"));
        }
        private void migrateColorDefault(String key,int previousDefault) {
            if(Integer.toString(previousDefault).equals(data.getProperty("visual."+key)))
                data.setProperty("visual."+key,"7");
        }
        public synchronized void save() {
            data.setProperty("starts", Long.toString(starts));
            data.setProperty("seconds", Long.toString(seconds));
            data.setProperty("trackLocations", Boolean.toString(trackLocations));
            data.setProperty("commissionMarkers", Boolean.toString(commissionMarkers));
            try {
                Files.createDirectories(file.getParent());
                Path temp=file.resolveSibling(file.getFileName()+".tmp");
                try (var out = Files.newOutputStream(temp)) { data.store(out, "Uns local statistics"); }
                try { Files.move(temp,file,StandardCopyOption.REPLACE_EXISTING,StandardCopyOption.ATOMIC_MOVE); }
                catch (AtomicMoveNotSupportedException ex) { Files.move(temp,file,StandardCopyOption.REPLACE_EXISTING); }
            } catch (IOException ex) { LOGGER.warn("Could not save Uns statistics",ex); }
        }
        public long daily(LocalDate date) { return number("day." + date); }
        public Map<String, Long> locations() {
            Map<String, Long> result = new LinkedHashMap<>();
            for (String key : data.stringPropertyNames()) if (key.startsWith("place.") && !key.equals("place.Unknown location"))
                result.put(key.substring(6), number(key));
            return result;
        }
        public void tick(Minecraft client) {
            long now = System.nanoTime();
            long elapsed = Math.min(now - lastTick, 5_000_000_000L);
            lastTick = now;
            boolean playing=client.level!=null && client.player!=null;
            if (!playing) {
                if(inWorld && dirtySeconds>0) { save(); dirtySeconds=0; }
                inWorld=playing; pending=0; return;
            }
            if(!inWorld) { inWorld=true; pending=0; return; }
            pending += elapsed;
            while(pending>=1_000_000_000L) {
                pending-=1_000_000_000L;
                seconds++;
                String day = "day." + LocalDate.now();
                data.setProperty(day, Long.toString(number(day) + 1));
                if (trackLocations) {
                    String place=SkyblockContext.area(client);
                    if(!place.isEmpty()) {
                        String key="place."+place;
                        data.setProperty(key,Long.toString(number(key)+1));
                    }
                }
                if (++dirtySeconds >= 10) { dirtySeconds = 0; save(); }
            }
        }
    }
}
