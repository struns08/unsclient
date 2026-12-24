package dev.uns.client;

import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/** Orbit angles belong to the mouse. Player rotation is sampled only on entry. */
public final class Freelook {
    private static final int[] DISTANCES={2,4,6,8,12,16,20};
    private static boolean active;
    private static double yaw,pitch;
    private static CameraType previous=CameraType.FIRST_PERSON;
    private Freelook() {}
    public static boolean active() { return active; }
    public static boolean controlsView() {
        if(!active) return false;
        var client=Minecraft.getInstance();
        return client.player!=null && client.getCameraEntity()==client.player
            && client.options.getCameraType()==CameraType.THIRD_PERSON_BACK;
    }
    public static void toggle() {
        var client=Minecraft.getInstance();
        if(active) { stop();return; }
        if(client.player==null || client.level==null) return;
        previous=client.options.getCameraType();
        yaw=client.player.getYRot();pitch=client.player.getXRot();
        active=true;
        client.options.setCameraType(CameraType.THIRD_PERSON_BACK);
    }
    private static void stop() {
        if(!active) return;
        active=false;
        Minecraft.getInstance().options.setCameraType(previous);
    }
    static void tick() {
        var client=Minecraft.getInstance();
        if(active && client.options.getCameraType()!=CameraType.THIRD_PERSON_BACK) active=false;
        if(active && (client.player==null || client.level==null)) stop();
        while(UnsClient.freelookKey.consumeClick()) {
            if(client.gui.screen()==null) toggle();
        }
    }
    public static void turn(double dx,double dy) {
        yaw+=dx*0.15;
        pitch=Mth.clamp(pitch+dy*0.15,-90.0,90.0);
    }
    public static float yaw() { return (float)yaw; }
    public static float pitch() { return (float)pitch; }
    public static Vec3 orbitPosition(Vec3 pivot) {
        int distance=DISTANCES[UnsClient.STATS.option("freelookDistance",1,DISTANCES.length)];
        return pivot.add(Vec3.directionFromRotation(pitch(),yaw()).scale(-distance));
    }
    public static void scroll(double amount) {
        if(amount==0) return;
        int index=UnsClient.STATS.option("freelookDistance",1,DISTANCES.length);
        int next=Math.max(0,Math.min(DISTANCES.length-1,index-(amount>0?1:-1)));
        if(next!=index) { UnsClient.STATS.setOption("freelookDistance",next);UnsClient.STATS.save(); }
    }
}
