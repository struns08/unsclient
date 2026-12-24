package dev.uns.client;

import net.minecraft.client.Minecraft;

/** Hold-only camera zoom; never changes the saved FOV or scrolls the hotbar. */
public final class Zoom {
    private static boolean held;
    private static float factor=4f;
    private static double viewScale=1;
    private static long lastFrame;
    private static boolean available() {
        var client=Minecraft.getInstance();
        return UnsClient.STATS.flag("zoom",true) && UnsClient.zoomKey!=null
            && client.player!=null && client.level!=null && client.gui.screen()==null
            && client.gui.overlay()==null && client.mouseHandler.isMouseGrabbed();
    }
    public static boolean active() {
        return available() && UnsClient.zoomKey.isDown();
    }
    private static boolean updateInput() {
        boolean down=active();
        if(down && !held) factor=UnsClient.STATS.option("zoomDefaultFactor",4,11);
        held=down;
        return down;
    }
    static void tick() {
        updateInput();
        if(!available()) {viewScale=1;lastFrame=0;}
        while(UnsClient.zoomKey.consumeClick()) {} // A held key must not leave queued toggle presses.
    }
    public static void scroll(double amount) {
        if(!updateInput() || amount==0) return;
        factor=Math.clamp((float)(factor*Math.pow(1.2,Math.clamp(amount,-5,5))),1.1f,40f);
    }
    public static float fov(float original) {
        boolean down=updateInput();
        if(!available()) {viewScale=1;lastFrame=0;return original;}
        long now=System.nanoTime();
        double elapsed=lastFrame==0?0:Math.min((now-lastFrame)/1_000_000_000d,0.1);
        lastFrame=now;
        double target=down?1d/factor:1d;
        if(UnsClient.STATS.flag("zoomAnimation",true)) {
            int duration=UnsClient.STATS.option("zoomAnimationDuration",300,601);
            // Interpolate the camera scale every frame, independent of FPS and game ticks.
            double blend=-Math.expm1(-4*elapsed/(Math.max(100,duration)/1000d));
            viewScale+=(target-viewScale)*blend;
            if(Math.abs(target-viewScale)<0.00001) viewScale=target;
        } else viewScale=target;
        return Math.max(1f,(float)(original*viewScale));
    }
    private Zoom() {}
}
