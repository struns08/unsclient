package dev.uns.client;

import java.util.List;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelExtractionEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import tech.thatgravyboat.skyblockapi.api.location.LocationAPI;

/** Read-only foraging Sweep preview, using Skyblocker's log limits and adjacency. */
final class SweepOverlay {
    static final int MODULE=91;
    private static ClientLevel world;
    private static List<BlockPos> blocks=List.of();
    private static BlockPos target;
    private static long builtAt;
    private static String context="";
    private static double sweep=-1;
    private static int ticks;
    static boolean enabled() {return UnsClient.STATS.flag("sweepOverlay",false);}
    static void init() {
        ClientTickEvents.END_CLIENT_TICK.register(mc->{
            if(world!=mc.level) {world=mc.level;clear();sweep=-1;ticks=0;}
            if(!enabled() || mc.player==null || mc.level==null || !SkyblockContext.onSkyblock(mc)) {clear();return;}
            if(ticks++%10==0) sweep=SweepPreviewRules.stat(SkyblockContext.tabLines(mc));
        });
        LevelExtractionEvents.END_EXTRACTION.register(ignored->render(Minecraft.getInstance()));
    }
    private static void clear() {blocks=List.of();target=null;context="";builtAt=0;}
    private static void render(Minecraft mc) {
        if(!enabled() || mc.level==null || world!=mc.level || mc.player==null || mc.gui.screen()!=null
            || mc.gui.hud.isHidden() || !SkyblockContext.onSkyblock(mc) || !mc.player.getMainHandItem().is(ItemTags.AXES)) {clear();return;}
        var island=LocationAPI.INSTANCE.getIsland();if(island==null) {clear();return;}
        String location=island.name();
        if(!List.of("HUB","THE_PARK","PRIVATE_ISLAND","GALATEA","TORRHUS_CANYON").contains(location)) {clear();return;}
        float delta=mc.getDeltaTracker().getGameTimeDeltaPartialTick(true);
        var hit=mc.player.pick(mc.player.blockInteractionRange(),delta,false);
        if(!(hit instanceof BlockHitResult block) || hit.getType()!=HitResult.Type.BLOCK
            || mc.hitResult!=null && mc.hitResult.getType()==HitResult.Type.ENTITY || !mc.level.hasChunkAt(block.getBlockPos())) {clear();return;}
        BlockPos aim=block.getBlockPos();BlockState state=mc.level.getBlockState(aim);
        String family=family(state,location);if(family.isEmpty()) {clear();return;}
        double stat=UnsClient.STATS.flag("sweepOverlayManual",false)?UnsClient.STATS.option("sweepOverlayStat",100,10001):sweep;
        var wood=location.equals("GALATEA")?(family.equals("fig")?SweepPreviewRules.Wood.FIG:SweepPreviewRules.Wood.MANGROVE)
            :location.equals("TORRHUS_CANYON")?SweepPreviewRules.Wood.HELIX:SweepPreviewRules.Wood.BASIC;
        int cap=SweepPreviewRules.limit(stat,wood);
        String settings=location+":"+family+":"+cap;
        long now=System.nanoTime();
        if(!aim.equals(target) || !settings.equals(context) || now-builtAt>=100_000_000L) {
            target=aim.immutable();context=settings;builtAt=now;
            blocks=SweepPreviewRules.connected(target,cap,pos->mc.level.hasChunkAt(pos)
                && family.equals(family(mc.level.getBlockState(pos),location)));
        }
        if(!blocks.isEmpty()) MiningAreaOverlays.draw("sweepOverlay",blocks,target,"",5);
    }
    static String family(BlockState state,String location) {
        if(location.equals("GALATEA")) {
            if(state.is(Blocks.STRIPPED_SPRUCE_LOG) || state.is(Blocks.STRIPPED_SPRUCE_WOOD)) return "fig";
            if(state.is(Blocks.MANGROVE_LOG) || state.is(Blocks.MANGROVE_WOOD)) return "mangrove";
            return "";
        }
        if(location.equals("TORRHUS_CANYON")) {
            if(state.is(Blocks.STRIPPED_BIRCH_LOG) || state.is(Blocks.STRIPPED_BIRCH_WOOD)) return "helix-birch";
            if(state.is(Blocks.STRIPPED_MANGROVE_LOG) || state.is(Blocks.STRIPPED_MANGROVE_WOOD)) return "helix-mangrove";
            return "";
        }
        if(location.equals("HUB")) return state.is(Blocks.OAK_LOG) || state.is(Blocks.OAK_WOOD)?"log":"";
        return state.is(BlockTags.LOGS)?"log":"";
    }
    private SweepOverlay() {}
}
