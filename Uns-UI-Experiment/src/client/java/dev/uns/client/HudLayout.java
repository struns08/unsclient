package dev.uns.client;

/** Shared screen-space positioning for the live HUD and its editor. */
final class HudLayout {
    record Bounds(int x,int y,int width,int height) {
        boolean contains(double px,double py) {
            return px>=x && py>=y && px<x+width && py<y+height;
        }
    }
    private static final int MARGIN=8;
    static Bounds bounds(int index,int screenW,int screenH,int baseW,int baseH) {
        float initial=Math.min(1f,Math.min(screenW*.43f/baseW,screenH*.40f/baseH));
        float scale=Math.min(initial*UnsClient.STATS.hudScale(index),
            Math.min(Math.max(1,screenW-2*MARGIN)/(float)baseW,Math.max(1,screenH-2*MARGIN)/(float)baseH));
        int w=Math.max(1,Math.round(baseW*scale)),h=Math.max(1,Math.round(baseH*scale));
        int travelX=Math.max(0,screenW-w-2*MARGIN),travelY=Math.max(0,screenH-h-2*MARGIN);
        int x,y;
        if(UnsClient.STATS.hasHudPosition(index)) {
            x=MARGIN+Math.round(travelX*UnsClient.STATS.hudPosition(index,true));
            y=MARGIN+Math.round(travelY*UnsClient.STATS.hudPosition(index,false));
        } else {
            if(index>=3) {
                x=screenW/2+(index==3?-w:0);
                y=screenH-48;
                return new Bounds(x,y,w,h);
            }
            int anchor=UnsClient.STATS.hudAnchor(index);
            x=MARGIN+((anchor&1)!=0?travelX:0);
            y=MARGIN+((anchor&2)!=0?travelY:0);
        }
        return new Bounds(x,y,w,h);
    }
    static void move(int index,Bounds bounds,int screenW,int screenH,double x,double y) {
        int tx=Math.max(0,screenW-bounds.width-2*MARGIN),ty=Math.max(0,screenH-bounds.height-2*MARGIN);
        UnsClient.STATS.setHudPosition(index,tx==0?0:(float)((x-MARGIN)/tx),ty==0?0:(float)((y-MARGIN)/ty));
    }
}


