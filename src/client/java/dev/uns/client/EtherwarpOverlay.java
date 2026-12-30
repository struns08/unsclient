package dev.uns.client;

import java.util.Optional;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.*;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;

/** NoFrills Etherwarp raycast/validity/feedback rules, bound to UNS configuration (GPL-3.0). */
public final class EtherwarpOverlay {
    private static final Minecraft mc=Minecraft.getInstance();
    private static boolean usedThisTick;
    public static boolean enabled() {return UnsClient.STATS.flag("etherwarpOverlay",false);}
    private static boolean on(String option,boolean initial) {return UnsClient.STATS.flag("etherwarp."+option,initial);}
    public static void init() {
        net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents.END_CLIENT_TICK.register(client->usedThisTick=false);
        net.fabricmc.fabric.api.client.rendering.v1.level.LevelExtractionEvents.END_EXTRACTION.register(context->{
            if(!enabled() || mc.player==null || mc.level==null || mc.gui.screen()!=null) return;
            int distance=getWarpDistance();if(distance==0) return;
            raycast(distance).ifPresent(pos->{
                boolean valid=isBlockValid(pos,0) && isBlockValid(pos,1) && isBlockValid(pos,2);
                int fill=color(valid,false),outline=color(valid,true);
                int style=UnsClient.STATS.option("etherwarp.style",0,3);
                var box=new AABB(pos);
                if(style!=1) Gizmos.cuboid(box,GizmoStyle.fill((fill&0xffffff)|0x7f000000)).setAlwaysOnTop();
                if(style!=0) Gizmos.cuboid(box,GizmoStyle.stroke(outline,1)).setAlwaysOnTop();
            });
        });
        net.fabricmc.fabric.api.event.player.UseItemCallback.EVENT.register((player,level,hand)->{use();return InteractionResult.PASS;});
        net.fabricmc.fabric.api.event.player.UseBlockCallback.EVENT.register((player,level,hand,hit)->{use();return InteractionResult.PASS;});
    }
    private static int color(boolean valid,boolean outline) {
        int choice=UnsClient.STATS.option("etherwarp."+(outline?"outline":"fill")+(valid?"Correct":"Wrong"),0,VisualFeatures.PALETTE.length+1);
        return choice==0?(valid?0xff00ff00:0xffff0000):VisualFeatures.color(choice-1);
    }
    private static int getWarpDistance() {
        if(mc.player==null) return 0;
        var custom=mc.player.getMainHandItem().get(DataComponents.CUSTOM_DATA);if(custom==null) return 0;
        var data=custom.copyTag();String id=data.getStringOr("id","");
        if(data.getByteOr("ethermerge",(byte)0)==1 && mc.options.keyShift.isDown()) {
            if(id.equals("ASPECT_OF_THE_END") || id.equals("ASPECT_OF_THE_VOID")) return 57+data.getIntOr("tuned_transmission",0);
        } else if(id.equals("ETHERWARP_CONDUIT")) return 57;
        return 0;
    }
    private static Optional<BlockPos> raycast(int distance) {
        if(mc.level==null || mc.player==null) return Optional.empty();
        float delta=mc.getDeltaTracker().getGameTimeDeltaPartialTick(true);
        Vec3 eye=mc.player.getEyePosition(delta),position=mc.player.getPosition(delta);
        Vec3 start=new Vec3(eye.x,position.y+mc.player.getEyeHeight(),eye.z);
        var hit=mc.level.clip(new EtherwarpRaycastContext(start,start.add(mc.player.getViewVector(delta).scale(distance)),ClipContext.Block.OUTLINE,ClipContext.Fluid.ANY,mc.player));
        if(hit.getType()!=HitResult.Type.BLOCK) return Optional.empty();
        var pos=hit.getBlockPos();var block=mc.level.getBlockState(pos).getBlock();
        return Optional.of(block instanceof FenceBlock || block instanceof FenceGateBlock || block instanceof WallBlock?pos.above():pos);
    }
    private static void sound() {
        Identifier id=Identifier.tryParse(UnsClient.STATS.textOption("etherwarp.sound","minecraft:block.note_block.pling"));
        if(id==null || !BuiltInRegistries.SOUND_EVENT.containsKey(id)) return;
        float volume=UnsClient.STATS.option("etherwarp.volume",100,501)/100f;
        float pitch=UnsClient.STATS.option("etherwarp.pitch",100,201)/100f;
        mc.getSoundManager().play(net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(BuiltInRegistries.SOUND_EVENT.getValue(id),pitch,volume));
    }
    private static void use() {
        if(!enabled() || usedThisTick || !on("soundEnabled",false) || !on("pinglessSound",true)) return;
        int distance=getWarpDistance();if(distance<=0) return;
        raycast(distance).ifPresent(pos->{if(isBlockValid(pos,0) && isBlockValid(pos,1) && isBlockValid(pos,2)) sound();});
        usedThisTick=true;
    }
    public static boolean sound(ClientboundSoundPacket packet) {
        if(!enabled() || !packet.getSound().value().equals(SoundEvents.ENDER_DRAGON_HURT) || packet.getPitch()!=0.53968257f) return false;
        if(on("soundEnabled",false) && !on("pinglessSound",true)) sound();
        return on("cancelSound",false);
    }
    private static boolean isBlockValid(BlockPos pos, int offset) {
        boolean isAbove = offset > 0;
        BlockState state = mc.level.getBlockState(pos.above(offset));
        return switch (state.getBlock()) {
            case WoolCarpetBlock ignored -> !isAbove;
            case PlayerHeadBlock ignored -> !isAbove;
            case SkullBlock ignored -> !isAbove;
            case WallSkullBlock ignored -> !isAbove;
            case CarpetBlock ignored -> !isAbove;
            case TrapDoorBlock ignored -> !isAbove;
            case HopperBlock ignored -> !isAbove;
            case StainedGlassPaneBlock ignored -> !isAbove;
            case IronBarsBlock ignored -> !isAbove;
            case AbstractCauldronBlock ignored -> !isAbove;
            case WallBannerBlock ignored -> !isAbove;
            case BannerBlock ignored -> !isAbove;
            case StandingSignBlock ignored -> !isAbove;
            case WallSignBlock ignored -> !isAbove;
            case AzaleaBlock ignored -> !isAbove;
            case LilyPadBlock ignored -> !isAbove;
            case LanternBlock ignored -> !isAbove;
            case LadderBlock ignored -> false;
            case AirBlock ignored -> true;
            case TorchBlock ignored -> true;
            case EndPortalBlock ignored -> false;
            case FlowerPotBlock ignored -> !isAbove;
            case DoorBlock ignored -> !isAbove;
            case BrewingStandBlock ignored -> !isAbove;
            case SnowLayerBlock ignored -> !isAbove;
            case PressurePlateBlock ignored -> !isAbove;
            case WeightedPressurePlateBlock ignored -> !isAbove;
            case HoneyBlock ignored -> !isAbove;
            default ->
                    isAbove ? !state.canOcclude() && !state.isCollisionShapeFullBlock(mc.level, pos) : state.canOcclude() || state.isCollisionShapeFullBlock(mc.level, pos);
        };
    }


}
