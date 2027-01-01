// Adapted from NoFrills cf4c6d8 (GPL-3.0); see META-INF/licenses/NoFrills-GPL-3.0.txt.
package dev.uns.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;

/** NoFrills' settings/defaults and transform order, backed by the existing client configuration. */
public final class Viewmodel {
    public record Toggle(String key,String title,String detail) {
        public boolean value() {return UnsClient.STATS.flag("viewmodel."+key,false);}
    }
    public record Value(String key,String title,String detail,double initial,double min,double max,double step) {
        public int steps() {return (int)Math.round((max-min)/step)+1;}
        public int initialIndex() {return (int)Math.round((initial-min)/step);}
        public double at(int index) {return min+Math.clamp(index,0,steps()-1)*step;}
        public double value() {return at(UnsClient.STATS.option("viewmodel."+key,initialIndex(),steps()));}
        public float valueFloat() {return (float)value();}
        public String label(int index) {
            double v=at(index);
            return key.equals("speed")?v==0?"Default":(int)v+" ticks":String.format(Locale.ROOT,key.startsWith("rot")?"%.1f deg":"%.2f",v);
        }
    }
    public static final Toggle noHaste=new Toggle("noHaste","No Haste","Prevent Haste and Mining Fatigue from affecting swing speed."),
        noEquip=new Toggle("noEquipAnim","No Equip Animation","Remove the item swapping animation."),
        applyToHand=new Toggle("applyToHand","Apply To Hand","Apply viewmodel changes to the empty hand."),
        noBowSwing=new Toggle("noBowSwing","No Bow Swing","Remove the swing animation while holding a bow."),
        noSwingReset=new Toggle("noSwingReset","No Swing Reset","Prevent a repeated swing from cancelling the current animation halfway through.");
    public static final Value speed=new Value("speed","Swing Speed","Custom swing duration in ticks. Set to 0 for normal timing.",0,0,100,1),
        offsetX=new Value("offsetX","Offset X","X position of the held item; mirrored for the offhand.",0,-2,2,.01),
        offsetY=new Value("offsetY","Offset Y","Y position of the held item.",0,-2,2,.01),
        offsetZ=new Value("offsetZ","Offset Z","Z position of the held item.",0,-2,2,.01),
        scaleX=new Value("scaleX","Scale X","X scale of the held item.",1,0,5,.01),
        scaleY=new Value("scaleY","Scale Y","Y scale of the held item.",1,0,5,.01),
        scaleZ=new Value("scaleZ","Scale Z","Z scale of the held item.",1,0,5,.01),
        rotX=new Value("rotX","Rotation X","Rotation around the X axis.",0,-180,180,.5),
        rotY=new Value("rotY","Rotation Y","Rotation around the Y axis.",0,-180,180,.5),
        rotZ=new Value("rotZ","Rotation Z","Rotation around the Z axis.",0,-180,180,.5),
        swingX=new Value("swingX","Swing X","X multiplier for the swing animation offset.",1,0,2,.01),
        swingY=new Value("swingY","Swing Y","Y multiplier for the swing animation offset.",1,0,2,.01),
        swingZ=new Value("swingZ","Swing Z","Z multiplier for the swing animation offset.",1,0,2,.01);
    public static final List<Toggle> TOGGLES=List.of(noHaste,noEquip,noBowSwing,noSwingReset,applyToHand);
    public static final List<Value> VALUES=List.of(speed,offsetX,offsetY,offsetZ,scaleX,scaleY,scaleZ,rotX,rotY,rotZ,swingX,swingY,swingZ);
    public static boolean enabled() {return UnsClient.STATS.flag("heldItemVisuals",false);}
    public static boolean self(LivingEntity entity) {return enabled()&&entity==Minecraft.getInstance().player;}
    public static void offset(PoseStack pose,boolean positiveX) {
        pose.translate((positiveX?1:-1)*offsetX.value(),offsetY.value(),offsetZ.value());
    }
    public static void itemOffset(PoseStack pose,InteractionHand hand,boolean empty) {
        if(enabled()&&(!empty||applyToHand.value()))offset(pose,hand==InteractionHand.MAIN_HAND);
    }
    public static void rotateAndScale(PoseStack pose) {
        if(!enabled())return;
        pose.rotateDegrees(Axis.XP,rotX.valueFloat());pose.rotateDegrees(Axis.YP,rotY.valueFloat());pose.rotateDegrees(Axis.ZP,rotZ.valueFloat());
        pose.scale(scaleX.valueFloat(),scaleY.valueFloat(),scaleZ.valueFloat());
    }
    public static void resetSettings() {
        for(var t:TOGGLES)UnsClient.STATS.setFlag("viewmodel."+t.key(),false);
        for(var v:VALUES)UnsClient.STATS.setOption("viewmodel."+v.key(),v.initialIndex());
    }
    private Viewmodel() {}
}
