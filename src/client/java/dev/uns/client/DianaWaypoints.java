package dev.uns.client;

import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.blockentity.BeaconRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.world.phys.Vec3;

/** A frame of SkyHanni-style world labels and beams, captured on the client thread. */
final class DianaWaypoints {
    static final RenderStateDataKey<DianaWaypoints> FRAME=RenderStateDataKey.create();
    private record Beam(BlockPos pos,int color) {}
    private record Label(Vec3 pos,FormattedCharSequence text,float left,float scale,int offset) {}
    private final List<Beam> beams=new ArrayList<>();
    private final List<Label> labels=new ArrayList<>();
    private final Vec3 viewer;
    private final float textScale;

    DianaWaypoints(Vec3 camera,float eyeHeight,float textScale) {
        this.viewer=camera.add(0,eyeHeight,0);
        this.textScale=textScale;
    }
    void beam(BlockPos pos,int color) {beams.add(new Beam(pos,color));}

    // Match WorldRenderUtils.drawDynamicText. Pull far labels towards the camera
    // along the same ray, scaling the text in proportion to the render distance.
    void label(BlockPos pos,Component text,float size,int offset) {
        var anchor=Vec3.atBottomCenterOf(pos.above());
        double distance=Math.max(5,viewer.distanceTo(Vec3.atLowerCornerOf(pos.above())));
        double renderDistance=Math.min(50,distance);
        var location=viewer.lerp(anchor.add(0,distance/15,0),renderDistance/distance);
        float scale=(float)(renderDistance/12*size*textScale*.05);
        labels.add(new Label(location,text.getVisualOrderText(),-Minecraft.getInstance().font.width(text)/2f,scale,offset));
    }
    static void submit(LevelRenderContext context) {
        var state=context.levelState();
        var frame=state.getData(FRAME);
        if(frame==null) return;
        var camera=state.cameraRenderState;
        var pose=context.poseStack();
        var collector=context.submitNodeCollector();
        for(var beam:frame.beams) {
            var p=beam.pos;
            pose.pushPose();
            pose.translate(p.getX()-camera.pos.x,p.getY()-camera.pos.y,p.getZ()-camera.pos.z);
            BeaconRenderer.submitBeaconBeam(pose,collector,BeaconRenderer.BEAM_LOCATION,1,
                Math.floorMod(state.gameTime,40)+state.worldPartialTicks,0,319,beam.color,.2f,.25f);
            pose.popPose();
        }
        for(var label:frame.labels) {
            var p=label.pos.subtract(camera.pos);
            pose.pushPose();
            pose.translate(p.x,p.y,p.z);
            pose.rotate(camera.orientation);
            pose.translate(0,-label.offset*label.scale,0);
            pose.scale(label.scale,-label.scale,label.scale);
            collector.submitText(pose,label.left,0,label.text,true,Font.DisplayMode.SEE_THROUGH,
                LightCoordsUtil.FULL_BRIGHT,0xffffffff,0,0);
            pose.popPose();
        }
    }
}
