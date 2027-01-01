package dev.uns.client.dungeon;

import dev.uns.client.DungeonTools;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelExtractionEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.resource.v1.ResourceLoader;
import net.fabricmc.fabric.api.resource.v1.pack.PackActivationType;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.level.block.state.BlockState;
import tech.thatgravyboat.skyblockapi.api.area.dungeon.DungeonAPI;
import tech.thatgravyboat.skyblockapi.api.location.LocationAPI;
import tech.thatgravyboat.skyblockapi.api.location.SkyBlockIsland;

import static dev.uns.client.DungeonTools.*;

public final class DungeonManager {
    static final DungeonAPI API=DungeonAPI.INSTANCE;
    static final PrimitiveCollector DRAW=new PrimitiveCollector();
    private static ClientLevel world;
    private static boolean running;
    private static final DungeonSessionState SESSION=new DungeonSessionState();
    static boolean hub,skyblock;
    static int ticks;
    static String floor="";
    private static int spring,lastPing;
    private static long lastServerTick;

    // Hypixel sends a ping per server tick. Keep timing tied to those ticks during lag.
    public static void serverTick(int ping) {
        if(!running || lastServerTick!=0 && ping==lastPing) return;
        lastPing=ping;lastServerTick=System.currentTimeMillis();
        advanceTimers();
    }
    private static void advanceTimers() {
        WaterboardOneFlow.INSTANCE.onServerTick();
        if(DungeonRun.freeze>0) {
            DungeonRun.freeze-=50;
            if(DungeonRun.freeze==0 && on("theProfessor.fireFreezeStaffTimer")) alert("Fire Freeze!");
        }
    }
    private static BlockPos previous;
    private DungeonManager() {}

    public static void init() {
        net.fabricmc.fabric.api.client.message.v1.ClientSendMessageEvents.ALLOW_COMMAND.register(command ->
            !command.startsWith("joininstance ") || !DungeonMenus.preventCreation());
        DungeonPuzzle.initSolvers();
        BloodCampHelper.init();
        net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientEntityEvents.ENTITY_UNLOAD.register((entity,level)->{
            if(running && level==world) DungeonSecrets.pickup(entity);
        });
        ResourceLoader.registerBuiltinPack(Identifier.fromNamespaceAndPath("uns","recolored_dungeon_items"),
            FabricLoader.getInstance().getModContainer("uns").orElseThrow(),PackActivationType.NORMAL);
        ClientReceiveMessageEvents.ALLOW_GAME.register((message,overlay)->{
            if(!skyblock) return true;
            String s=clean(message.getString());
            if(overlay) {if(running) DungeonSecrets.actionBar(s);return true;}
            return DungeonRun.chat(s);
        });
        net.fabricmc.fabric.api.event.player.UseItemCallback.EVENT.register((player,level,hand)->{
            if(running && level==world && on("secretCompass") && "SECRET_TRACKER".equals(id(player.getItemInHand(hand))))
                SecretCompass.use();
            return InteractionResult.PASS;
        });
        UseBlockCallback.EVENT.register((p,l,h,hit)->{
            if(running && h==InteractionHand.MAIN_HAND && l==world) DungeonSecrets.interact(hit.getBlockPos());
            return InteractionResult.PASS;
        });
        LevelExtractionEvents.END_EXTRACTION.register(context->{
            var mc=Minecraft.getInstance();
            if(!skyblock || mc.player==null || mc.level!=world || mc.gui.hud.isHidden()) return;
            if(hub) DungeonSecrets.race();
            if(!running) return;
            for(var puzzle:DungeonPuzzle.ALL) if(puzzle.shouldSolve()) puzzle.extractRendering(DRAW);
            if(isInBoss() && floor7()) {
                ArrowAlign.extractRendering(DRAW);LightsOn.extractRendering(DRAW);
                SimonSays.extractRendering(DRAW);TargetPractice.extractRendering(DRAW);
                DungeonRun.drawGoldor();
            }
            DungeonSecrets.draw();
            DungeonMobs.draw();
            BloodCampHelper.extractRendering(DRAW);
        });
        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("uns","dungeons"),(g,d)->{
            var mc=Minecraft.getInstance();
            if(skyblock && mc.player!=null && mc.level==world && !mc.gui.hud.isHidden()) DungeonHud.draw(g);
        });
        ScreenEvents.AFTER_INIT.register((mc,s,w,h)->DungeonMenus.install(s));
    }
    static String clean(String raw) {return raw.replaceAll("§.","").strip();}
    public static void tick(Minecraft mc,boolean modulesEnabled,boolean inSkyblock) {
        var island=LocationAPI.INSTANCE.getIsland();
        var signal=island==null?DungeonSessionState.Island.UNKNOWN:island==SkyBlockIsland.THE_CATACOMBS?DungeonSessionState.Island.CATACOMBS:
            island==SkyBlockIsland.DUNGEON_HUB?DungeonSessionState.Island.DUNGEON_HUB:DungeonSessionState.Island.OTHER;
        signal=DungeonContextRules.classify(signal,board(mc));
        var state=SESSION.update(mc.level,tech.thatgravyboat.skyblockapi.api.profile.profile.ProfileAPI.INSTANCE.getProfileUuid(),modulesEnabled,mc.player!=null,
            inSkyblock || LocationAPI.INSTANCE.isOnSkyBlock(),signal,System.nanoTime()/1_000_000L);
        if(state.reset())resetRunData();
        world=mc.level;running=state.active();skyblock=state.skyblock();hub=state.hub();
        if(state.entered())DungeonMap.enter();
        if(!skyblock || mc.player==null || mc.level==null) return;
        ticks++;
        DungeonParty.tick(mc);
        DungeonRun.cooldown();
        if(!running) return;
        if(System.currentTimeMillis()-lastServerTick>1000) advanceTimers();
        if(DungeonSecrets.wantsRooms()) RoomIndex.start();
        if(API.getDungeonFloor()!=null) floor=API.getDungeonFloor().name();
        if(ticks%5==1) {
            DungeonRun.update(mc);DungeonMobs.update(mc);
        }
        DungeonMap.update(mc);
        DungeonSecrets.tick(mc);
        BlockPos here=mc.player.blockPosition();
        if(previous!=null && previous.distSqr(here)>9 && TeleportMaze.INSTANCE.shouldSolve())
            TeleportMaze.INSTANCE.onTeleport(mc,previous,here);
        previous=here.immutable();
        for(var puzzle:DungeonPuzzle.ALL) if(puzzle.shouldSolve()) {
            puzzle.tick(mc);
        }
    }
    public static void reset() {
        SESSION.clear();resetRunData();
    }
    private static void resetRunData() {
        running=hub=skyblock=false;world=null;previous=null;floor="";ticks=spring=0;lastServerTick=0;
        DungeonSecrets.reset();DungeonRun.reset();DungeonMobs.reset();BloodCampHelper.reset();DungeonMap.reset();
        DungeonMenus.reset();DungeonParty.reset();
        SimonSays.reset();ArrowAlign.reset();TargetPractice.reset();
    }
    public static boolean active() {return running;}
    static boolean isInBoss() {return running && DungeonRun.boss;}
    static boolean floor7() {return floor.endsWith("7");}
    static Room getCurrentRoom() {return DungeonSecrets.current;}
    static boolean isCurrentRoomMatched() {return getCurrentRoom()!=null;}
    public static void block(BlockPos pos,BlockState before,BlockState after) {
        if(!running || !floor7() || !isInBoss()) return;
        SimonSays.onBlockUpdate(pos,before,after);
        TargetPractice.onBlockStateUpdate(pos,before,after);
    }
    public static int glow(Entity e) {return running?DungeonMobs.glow(e):0;}
    public static boolean hidden(Entity e) {return running && DungeonMobs.hidden(e);}
    public static void particle(net.minecraft.network.protocol.game.ClientboundLevelParticlesPacket packet) {
        if(running) SecretCompass.particle(packet);
    }
    public static boolean hideParticles() {return running && DungeonRun.terracotta && on("terracotta.hideParticles");}
    public static void border(int warning) {
        if(running && warning==10000 && on("shadowAssassin") && !(floor.endsWith("3") && isInBoss())) alert("Shadow Assassin Jumping!");
    }
    public static boolean sound(ClientboundSoundPacket packet) {
        if(!running) return false;
        String path=packet.getSound().value().location().getPath();
        if(floor7() && isInBoss() && on("springBoots")) {
            var p=Minecraft.getInstance().player;
            if(path.equals("entity.firework_rocket.launch") || path.equals("entity.generic.eat")) spring=0;
            if(path.equals("block.note_block.pling") && p!=null && p.isShiftKeyDown()
                && "SPRING_BOOTS".equals(id(p.getItemBySlot(EquipmentSlot.FEET))) && ++spring==5) alert("Spring Boots ready!");
        }
        if(path.equals("block.chest.open") || path.equals("block.chest.close")) return on("muteChest");
        return path.equals("block.lever.click") && on("muteLever");
    }
    static void alert(String s) {title(s);sound("entity.experience_orb.pickup",1);}
    static void title(String s) {
        var hud=Minecraft.getInstance().gui.hud;
        hud.setTimes(1,25,6);hud.setTitle(Component.literal(s).withColor(0xffcc55));
    }
    public static void chime() {sound(text("chime","entity.experience_orb.pickup"),(number("pitch",5,16)+5)/10f);}
    static void sound(String s,float pitch) {
        var key=Identifier.tryParse(s.strip());
        if(key==null || !BuiltInRegistries.SOUND_EVENT.containsKey(key)) return;
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(BuiltInRegistries.SOUND_EVENT.getValue(key),pitch,1));
    }
    static void party(String text) {
        var conn=Minecraft.getInstance().getConnection();
        if(conn!=null && !text.isBlank()) conn.sendCommand("pc "+text.replaceAll("[\\r\\n]"," ").substring(0,Math.min(text.length(),220)));
    }
    public static void preview(Screen parent) {RoomIndex.start();Minecraft.getInstance().gui.setScreen(new RoomPreview(parent));}
}
