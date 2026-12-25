package dev.uns.client.dungeon;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.gizmos.TextGizmo;
import net.minecraft.network.chat.Component;
import net.minecraft.util.ARGB;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Client extraction primitives shared by room solvers, devices and secret markers. */
final class PrimitiveCollector {
    static float[] getFloatComponents(DyeColor color) {
        int rgb=color.getTextureDiffuseColor();
        return new float[]{ARGB.redFloat(rgb),ARGB.greenFloat(rgb),ARGB.blueFloat(rgb)};
    }
    static int interpolate(int a,int b,double f) {return ARGB.srgbLerp((float)f,a,b);}
    static AABB getBlockBoundingBox(ClientLevel level,BlockPos pos) {
        return getBlockBoundingBox(level,level.getBlockState(pos),pos);
    }
    static AABB getBlockBoundingBox(ClientLevel level,BlockState state,BlockPos pos) {
        var shape=state.getShape(level,pos);
        return shape.isEmpty()?new AABB(pos):shape.bounds().move(pos);
    }
    private static int tint(float[] rgb,float a) {
        return ARGB.colorFromFloat(a,rgb[0],rgb[1],rgb[2]);
    }
    void submitFilledBox(BlockPos p,float[] rgb,float alpha,boolean through) {
        submitFilledBox(new AABB(p),rgb,alpha,through);
    }
    void submitFilledBox(AABB box,float[] rgb,float alpha,boolean through) {
        var g=Gizmos.cuboid(box,GizmoStyle.fill(tint(rgb,alpha)));
        if(through) g.setAlwaysOnTop();
    }
    void submitOutlinedBox(BlockPos p,float[] rgb,float width,boolean through) {
        submitOutlinedBox(new AABB(p),rgb,width,through);
    }
    void submitOutlinedBox(AABB box,float[] rgb,float width,boolean through) {
        var g=Gizmos.cuboid(box,GizmoStyle.stroke(tint(rgb,1),width));
        if(through) g.setAlwaysOnTop();
    }
    void submitLineFromCursor(Vec3 target,float[] rgb,float alpha,float width) {
        var cam=Minecraft.getInstance().gameRenderer.mainCamera();
        Gizmos.line(cam.position().add(new Vec3(cam.forwardVector())),target,tint(rgb,alpha),width).setAlwaysOnTop();
    }
    void submitLinesFromPoints(Vec3[] points,float[] rgb,float alpha,float width,boolean through) {
        for(int i=1;i<points.length;i++) {
            var g=Gizmos.line(points[i-1],points[i],tint(rgb,alpha),width);
            if(through) g.setAlwaysOnTop();
        }
    }
    void submitText(Component text,Vec3 pos,boolean through) {
        var color=text.getStyle().getColor();
        label(text.getString(),pos,color==null?0xffffffff:color.getValue()|0xff000000,through);
    }
    static void label(String text,Vec3 pos,int color,boolean through) {
        float scale=(float)Math.clamp(pos.distanceTo(Minecraft.getInstance().gameRenderer.mainCamera().position())/14,.8,7);
        var g=Gizmos.billboardText(text,pos,TextGizmo.Style.forColorAndCentered(color).withScale(scale));
        if(through) g.setAlwaysOnTop();
    }
}
