package dev.uns.client;

/** Shared artwork for HUD textures. Text and item stacks are drawn at GUI resolution. */
final class HudStyle {
    static final int TITLE_X=27;
    static final int LABEL=0xffe1e5f0;
    static final int MUTED=0xffadb3c5;
    static final int GOLD=0xffffd88b;

    static void frame(SmoothCanvas c,int w,int h,int accent) {
        c.gradientRound(0,0,w,h,6,Ui.mix(0xe80d111c,Ui.alpha(accent,0.91f),.064f),0xe8080b12);
        c.stroke(.5f,.5f,w-1,h-1,5.5f,.8f,0x48596178);
        c.gradientH(8,.5f,w-16,.85f,.4f,Ui.alpha(accent,.62f),Ui.alpha(accent,.02f));
    }

    static void panel(SmoothCanvas c,int w,int h,int accent,String icon) {
        frame(c,w,h,accent);
        c.round(7,5,15,15,4,Ui.alpha(accent,.14f));
        new Ui(c).icon(icon,9,7,11,accent);
        c.gradientH(8,23,w-16,.8f,.4f,Ui.alpha(accent,.35f),0x14ffffff);
    }

    static void meter(SmoothCanvas c,float x,float y,float w,float h,float ratio,int accent) {
        c.round(x,y,w,h,h/2,0x25ccd5eb);
        float fill=Math.clamp(ratio,0f,1f)*w;
        if(fill>0) c.gradientH(x,y,fill,h,h/2,Ui.mix(accent,0xff101523,.28f),Ui.mix(accent,0xffffffff,.15f));
    }

    private HudStyle() {}
}
