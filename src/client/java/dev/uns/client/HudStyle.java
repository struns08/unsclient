package dev.uns.client;

/** Shared artwork for HUD textures. Text and item stacks are drawn at GUI resolution. */
final class HudStyle {
    private static int module=-1;
    static void use(int index) {module=index;}
    static int design() {
        return designFor(module);
    }
    static int defaultDesign() {
        return Math.max(1,UnsClient.STATS.option("hudDesign",1,4));
    }
    // The picker uses 0 for Follow default, then Light, Dark and Glass.
    // Preserve the terminal's original 0..2 and existing HUD overrides at 2..4.
    static int choiceFor(int index) {
        if(index==37) {
            int style=UnsClient.STATS.option("itemTerminalDesign",3,4);
            return style==3?0:style+1;
        }
        int choice=index<0?0:UnsClient.STATS.option("hudDesign."+index,0,5);
        return choice==0?0:Math.max(1,choice-1);
    }
    static void setChoice(int index,int choice) {
        if(index==37) UnsClient.STATS.setOption("itemTerminalDesign",choice==0?3:choice-1);
        else UnsClient.STATS.setOption("hudDesign."+index,choice==0?0:choice+1);
    }
    static int designFor(int index) {
        int choice=choiceFor(index);
        return choice==0?defaultDesign():choice;
    }
    static int token(int color) {return color ^ (design()<<24);}
    static int textColor(int color) {
        if(design()!=1) return color;
        int rgb=color&0xffffff;
        if(rgb==0xffffff || rgb==0xf0eff7 || rgb==0xe1e5f0 || rgb==0xadb3c5 || rgb==0xa4a6ba)
            return (color&0xff000000)|0x303030;
        return color;
    }
    static void graphicsFrame(net.minecraft.client.gui.GuiGraphicsExtractor g,int x,int y,int w,int h) {
        graphicsFrame(g,x,y,w,h,design(),1f);
    }
    private static int fade(int color,float opacity) {return (Math.round((color>>>24)*Math.clamp(opacity,0f,1f))<<24)|(color&0xffffff);}
    static void graphicsFrame(net.minecraft.client.gui.GuiGraphicsExtractor g,int x,int y,int w,int h,int design,float opacity) {
        if(design==3) {
            g.fill(x,y,x+w,y+h,fade(0x7014171b,opacity));
            g.fill(x,y,x+w,y+1,fade(0x55ffffff,opacity));
            g.fill(x,y+h-1,x+w,y+h,fade(0x44000000,opacity));
            return;
        }
        boolean dark=design==2;
        g.fill(x,y,x+w,y+h,fade(0xff171717,opacity));
        g.fill(x+1,y+1,x+w-1,y+h-1,fade(dark?0xff303030:0xffc6c6c6,opacity));
        g.fill(x+1,y+1,x+w-1,y+3,fade(dark?0xff707070:0xffffffff,opacity));
        g.fill(x+1,y+1,x+3,y+h-1,fade(dark?0xff707070:0xffffffff,opacity));
        g.fill(x+2,y+h-3,x+w-1,y+h-1,fade(dark?0xff141414:0xff555555,opacity));
        g.fill(x+w-3,y+2,x+w-1,y+h-1,fade(dark?0xff141414:0xff555555,opacity));
    }
    static void minecraftFrame(SmoothCanvas c,int w,int h) {
        if(design()==3) {
            c.round(0,0,w,h,4,0x7014171b);
            c.stroke(.5f,.5f,w-1,h-1,4,.7f,0x38ffffff);
            return;
        }
        boolean dark=design()==2;
        c.fill(0,0,w,h,0xff171717);
        c.fill(1,1,w-2,h-2,dark?0xff303030:0xffc6c6c6);
        c.fill(1,1,w-2,2,dark?0xff707070:0xffffffff);
        c.fill(1,1,2,h-2,dark?0xff707070:0xffffffff);
        c.fill(2,h-3,w-3,2,dark?0xff141414:0xff555555);
        c.fill(w-3,2,2,h-3,dark?0xff141414:0xff555555);
    }
    static final int TITLE_X=27;
    static final int LABEL=0xffe1e5f0;
    static final int MUTED=0xffadb3c5;
    static final int GOLD=0xffffd88b;

    static void frame(SmoothCanvas c,int w,int h,int accent) {
        if(design()!=0) {minecraftFrame(c,w,h);return;}
        c.gradientRound(0,0,w,h,6,Ui.mix(0xe80d111c,Ui.alpha(accent,0.91f),.064f),0xe8080b12);
        c.stroke(.5f,.5f,w-1,h-1,5.5f,.8f,0x48596178);
        c.gradientH(8,.5f,w-16,.85f,.4f,Ui.alpha(accent,.62f),Ui.alpha(accent,.02f));
    }

    static void panel(SmoothCanvas c,int w,int h,int accent,String icon) {
        frame(c,w,h,accent);
        if(design()!=0) {
            new Ui(c).icon(icon,9,7,11,design()==1?0xff454545:accent);
            c.fill(7,23,w-14,1,design()==1?0xff777777:0xff686868);
            return;
        }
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
