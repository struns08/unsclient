package dev.uns.client;

import java.util.*;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelExtractionEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.gizmos.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import tech.thatgravyboat.skyblockapi.api.location.LocationAPI;

/** Observed local tree cuts, estimated until an actual regrowth has been observed. */
public final class TreeRegrowth {
    static final int MODULE=92;
    private static final RegrowthTimers TIMERS=new RegrowthTimers();
    private static ClientLevel world;
    private static BlockPos recentChop;
    private static long attackedAt;
    public static boolean enabled() {return UnsClient.STATS.flag("treeRegrowth",false);}
    static void init() {
        ClientTickEvents.END_CLIENT_TICK.register(mc->{if(!enabled() || world!=mc.level) {TIMERS.clear();recentChop=null;world=mc.level;}});
        LevelExtractionEvents.END_EXTRACTION.register(ignored->render());
    }
    private static boolean valid(Minecraft mc) {
        if(!enabled()) return false;
        var island=LocationAPI.INSTANCE.getIsland();
        return mc.player!=null && mc.level!=null && SkyblockContext.onSkyblock(mc) && island!=null
            && List.of("HUB","THE_PARK","PRIVATE_ISLAND","GALATEA","TORRHUS_CANYON").contains(island.name());
    }
    private static long now() {return System.nanoTime()/1000000;}
    private static String family(BlockState state) {
        String id=net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath();
        return id.replace("stripped_","").replace("_wood","_log");
    }
    private static String key(String family) {
        var island=LocationAPI.INSTANCE.getIsland();return "treeRegrowthLearned."+(island==null?"":island.name())+"."+family;
    }
    public static void broken(BlockPos pos,BlockState oldState) {
        var mc=Minecraft.getInstance();if(!valid(mc) || !oldState.is(BlockTags.LOGS)) return;
        if(world!=mc.level) {TIMERS.clear();world=mc.level;}
        String family=family(oldState);
        int fallback=5+UnsClient.STATS.option("treeRegrowthSeconds",55,596);
        int seconds=UnsClient.STATS.flag("treeRegrowthLearn",true)?UnsClient.STATS.option(key(family),fallback,1801):fallback;
        TIMERS.cut(pos,family,now(),seconds*1000L);
    }
    public static void attacking(BlockPos pos) {
        var mc=Minecraft.getInstance();if(!valid(mc) || !mc.level.getBlockState(pos).is(BlockTags.LOGS)) return;
        if(world!=mc.level) {TIMERS.clear();world=mc.level;}
        recentChop=pos.immutable();attackedAt=now();
    }
    public static void serverChanged(BlockPos pos,BlockState oldState,BlockState newState) {
        var mc=Minecraft.getInstance();
        if(!valid(mc) || mc.level!=world) return;
        if(newState.is(BlockTags.LOGS)) {changed(pos,newState);return;}
        // Custom tree-health systems can remove logs before vanilla destroyBlock
        // succeeds. Associate their server removals only with our recent chopping.
        if(recentChop!=null && now()-attackedAt<2000 && oldState.is(BlockTags.LOGS)
            && Math.abs(pos.getX()-recentChop.getX())<=6 && Math.abs(pos.getZ()-recentChop.getZ())<=6
            && Math.abs(pos.getY()-recentChop.getY())<=32) broken(pos,oldState);
    }
    public static void changed(BlockPos pos,BlockState newState) {
        var mc=Minecraft.getInstance();if(!valid(mc) || mc.level!=world || !newState.is(BlockTags.LOGS)) return;
        var tree=TIMERS.restored(pos);if(tree==null) return;
        long elapsed=now()-tree.cutAt();
        if(UnsClient.STATS.flag("treeRegrowthLearn",true) && elapsed>=2000 && elapsed<=1800000
            && tree.family().equals(family(newState))) UnsClient.STATS.setOption(key(tree.family()),(int)Math.round(elapsed/1000d));
    }
    static void reset() {TIMERS.clear();recentChop=null;}
    private static void render() {
        var mc=Minecraft.getInstance();if(!valid(mc) || mc.level!=world || mc.gui.screen()!=null || mc.gui.hud.isHidden()) return;
        long now=now();int color=VisualFeatures.color(UnsClient.STATS.option("treeRegrowthColor",5,VisualFeatures.PALETTE.length));
        int range=16+UnsClient.STATS.option("treeRegrowthRange",48,113);
        for(var tree:TIMERS.snapshot(now)) {
            if(!mc.level.hasChunkAt(tree.anchor()) || mc.player.distanceToSqr(Vec3.atCenterOf(tree.anchor()))>range*(double)range) continue;
            // A loaded log is authoritative even when the update arrived during a menu.
            if(mc.level.getBlockState(tree.anchor()).is(BlockTags.LOGS)) {changed(tree.anchor(),mc.level.getBlockState(tree.anchor()));continue;}
            long seconds=Math.max(0,(tree.readyAt()-now+999)/1000);
            String text=seconds>0?"~"+seconds+"s":"~Ready";
            Gizmos.cuboid(new AABB(tree.anchor()).inflate(.003),GizmoStyle.stroke(color,1.5f));
            Gizmos.billboardText(text,Vec3.atCenterOf(tree.anchor()).add(0,.8,0),TextGizmo.Style.forColorAndCentered(color).withScale(.8f));
        }
    }
    private TreeRegrowth() {}
}
