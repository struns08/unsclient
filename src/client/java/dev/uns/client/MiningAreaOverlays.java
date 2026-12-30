package dev.uns.client;

import java.util.List;
import java.util.Locale;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelExtractionEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.gizmos.TextGizmo;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import tech.thatgravyboat.skyblockapi.api.location.LocationAPI;

/** Native block previews. Never clicks, mines, sends commands, or edits the world. */
public final class MiningAreaOverlays {
    static final int SPREAD_MODULE=85,PICKOBULUS_MODULE=86;
    private static ClientLevel world;
    private static int ticks;
    private static List<BlockPos> spread=List.of(),pickobulus=List.of();
    private static BlockPos spreadTarget,pickobulusTarget;
    private static final SpreadPreviewCache SPREAD_CACHE=new SpreadPreviewCache();
    private static net.minecraft.world.item.component.CustomData lastToolData;
    private static boolean lastToolValid;
    private record SpreadContext(int depth,int cap,int feetY,boolean protectFeet,String family,MiningPreviewBlocks.Scope scope,String island) {}
    static boolean spreadEnabled() {return UnsClient.STATS.flag("miningSpreadOverlay",false);}
    static boolean pickobulusEnabled() {return UnsClient.STATS.flag("pickobulusArea",false);}
    static void init() {
        ClientTickEvents.END_CLIENT_TICK.register(MiningAreaOverlays::tick);
        LevelExtractionEvents.END_EXTRACTION.register(context->{
            var mc=Minecraft.getInstance();
            if(world!=mc.level || mc.player==null || mc.gui.screen()!=null || mc.gui.hud.isHidden()) return;
            if(spreadEnabled() && SkyblockContext.onSkyblock(mc) && miningTool(mc.player.getMainHandItem())) {
                refreshSpread(mc);draw("miningSpreadOverlay",spread,spreadTarget,"",0);
            } else clearSpread();
            if(pickobulusEnabled()) draw("pickobulusArea",pickobulus,pickobulusTarget,"Pickobulus: "+pickobulus.size()+" predicted blocks",4);
        });
    }
    private static void clearSpread() {spread=List.of();spreadTarget=null;SPREAD_CACHE.clear();}
    private static void clear() {clearSpread();pickobulus=List.of();pickobulusTarget=null;}
    public static void blockChanged(BlockPos pos) {if(spreadEnabled()) SPREAD_CACHE.changed(pos);}
    private static void tick(Minecraft mc) {
        ticks++;
        if(world!=mc.level) {clear();world=mc.level;}
        if(!spreadEnabled() && !pickobulusEnabled()) {clear();return;}
        if(mc.player==null || mc.level==null || mc.gui.screen()!=null || !SkyblockContext.onSkyblock(mc) || !miningTool(mc.player.getMainHandItem())) {clear();return;}
        if(!spreadEnabled()) clearSpread();
        if(pickobulusEnabled() && ticks%2==0) updatePickobulus(mc);
        else if(!pickobulusEnabled()) {pickobulus=List.of();pickobulusTarget=null;}
    }
    private static boolean miningTool(ItemStack item) {
        if(item.is(ItemTags.PICKAXES)) return true;
        var data=item.get(DataComponents.CUSTOM_DATA);
        if(data==null) return false;
        if(data!=lastToolData) {
            String id=data.copyTag().getStringOr("id","");
            lastToolData=data;lastToolValid=id.contains("DRILL") || id.contains("PICKAXE") || id.equals("GEMSTONE_GAUNTLET");
        }
        return lastToolValid;
    }
    private static boolean hasPickobulus(ItemStack item) {
        var lore=item.get(DataComponents.LORE);
        if(lore!=null && lore.lines().stream().anyMatch(line->line.getString().replaceAll("§.","").contains("Pickobulus"))) return true;
        // Drills may omit the ability from their item lore while the tab list still identifies it.
        return SkyblockContext.tabLines(Minecraft.getInstance()).stream().anyMatch(line->line.strip().startsWith("Pickobulus:"));
    }
    private static MiningPreviewBlocks.Scope scope() {
        var api=LocationAPI.INSTANCE;var island=api.getIsland();if(island==null) return null;
        String id=island.name();
        if(id.equals("MINESHAFT")) return MiningPreviewBlocks.Scope.MINESHAFT;
        if(id.equals("CRYSTAL_HOLLOWS")) return MiningPreviewBlocks.Scope.HOLLOWS;
        if(id.equals("DWARVEN_MINES")) {
            String area=api.getArea()==null?"":api.getArea().getName().toLowerCase(Locale.ROOT);
            if(area.contains("glacite tunnels") || area.contains("great glacite lake")) return MiningPreviewBlocks.Scope.TUNNELS;
            return MiningPreviewBlocks.Scope.REGENERATING;
        }
        if(id.equals("GOLD_MINES") || id.equals("DEEP_CAVERNS")) return MiningPreviewBlocks.Scope.REGENERATING;
        return null;
    }
    private static void refreshSpread(Minecraft mc) {
        // hitResult can still point at a block removed by local mining or a server update.
        // Re-pick against the current world, but rebuild the bounded BFS only when needed.
        float delta=mc.getDeltaTracker().getGameTimeDeltaPartialTick(true);
        var hit=mc.player.pick(mc.player.blockInteractionRange(),delta,false);
        if(!(hit instanceof BlockHitResult block) || hit.getType()!=HitResult.Type.BLOCK
            || mc.hitResult!=null && mc.hitResult.getType()==HitResult.Type.ENTITY) {clearSpread();return;}
        BlockPos target=block.getBlockPos();
        if(!mc.level.hasChunkAt(target)) {clearSpread();return;}
        var island=LocationAPI.INSTANCE.getIsland();
        var scope=scope();
        if(scope==null && (island==null || !List.of("THE_END","CRIMSON_ISLE").contains(island.name()))) {clearSpread();return;}
        String family=MiningPreviewBlocks.family(mc.level.getBlockState(target));
        int depth=1+UnsClient.STATS.option("miningSpreadOverlayDepth",1,4);
        int cap=16+16*UnsClient.STATS.option("miningSpreadOverlayLimit",3,8);
        boolean protectFeet=mc.player.getXRot()<=0;
        int feetY=mc.player.blockPosition().getY();
        var context=new SpreadContext(depth,cap,feetY,protectFeet,family,scope,island==null?"":island.name());
        long now=System.nanoTime();
        if(!SPREAD_CACHE.needsRefresh(target,context,now)) return;
        spreadTarget=null;spread=List.of();
        SPREAD_CACHE.rebuilt(target,context,now);
        if(family.isEmpty()) return;
        var result=MiningPreviewRules.spread(target,depth,cap,pos->(!protectFeet || pos.getY()>=feetY)
            && mc.level.hasChunkAt(pos) && family.equals(MiningPreviewBlocks.family(mc.level.getBlockState(pos))));
        spread=result.blocks();spreadTarget=target.immutable();
    }
    private static void updatePickobulus(Minecraft mc) {
        pickobulus=List.of();pickobulusTarget=null;
        var scope=scope();if(scope==null || !hasPickobulus(mc.player.getMainHandItem())) return;
        if(!UnsClient.STATS.flag("pickobulusAreaOnCooldown",true) && SkyblockContext.tabLines(mc).stream()
            .anyMatch(line->line.strip().startsWith("Pickobulus: ") && !line.strip().equals("Pickobulus: Available"))) return;
        // Same launch origin, range and collision rule as Skyblocker's PickobulusHelper.
        Vec3 start=mc.player.getEyePosition().add(0,.53625,0);
        var hit=mc.level.clip(new ClipContext(start,start.add(mc.player.getLookAngle().scale(20)),ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,mc.player));
        if(hit.getType()!=HitResult.Type.BLOCK) return;
        pickobulusTarget=hit.getBlockPos().immutable();
        pickobulus=MiningPreviewRules.pickobulus(pickobulusTarget,pos->mc.level.hasChunkAt(pos)
            ?MiningPreviewBlocks.pickobulus(mc.level.getBlockState(pos),scope):MiningPreviewRules.SOLID);
    }
    static void draw(String key,List<BlockPos> blocks,BlockPos target,String label,int initialColor) {
        if(target==null) return;
        var level=Minecraft.getInstance().level;
        if(level==null || !level.hasChunkAt(target) || level.getBlockState(target).isAir()
            || key.equals("miningSpreadOverlay") && level.getBlockState(target).is(net.minecraft.world.level.block.Blocks.BEDROCK)) return;
        int color=VisualFeatures.color(UnsClient.STATS.option(key+"Color",initialColor,VisualFeatures.PALETTE.length));
        boolean fill=UnsClient.STATS.flag(key+"Fill",false);
        int alpha=Math.round((5+5*UnsClient.STATS.option(key+"Opacity",1,12))*2.55f);
        for(var pos:blocks) {
            if(!level.hasChunkAt(pos) || level.getBlockState(pos).isAir() || level.getBlockState(pos).is(net.minecraft.world.level.block.Blocks.BEDROCK)) continue;
            var box=new AABB(pos).inflate(.002);
            Gizmos.cuboid(box,GizmoStyle.stroke(color,1.5f));
            if(fill) Gizmos.cuboid(box,GizmoStyle.fill((color&0xffffff)|alpha<<24));
        }
        Gizmos.cuboid(new AABB(target).inflate(.006),GizmoStyle.stroke(0xffffffff,2));
        if(UnsClient.STATS.flag(key+"TargetFill",true))
            Gizmos.cuboid(new AABB(target).inflate(.003),GizmoStyle.fill((color&0xffffff)|alpha<<24));
        if(!label.isEmpty() && UnsClient.STATS.flag(key+"Label",true)
            && !(key.equals("pickobulusArea") && UnsClient.STATS.flag("pickobulusAreaHideText",true)))
            Gizmos.billboardText(label,Vec3.atCenterOf(target).add(0,1,0),TextGizmo.Style.forColorAndCentered(color).withScale(.8f));
    }
    private MiningAreaOverlays() {}
}
