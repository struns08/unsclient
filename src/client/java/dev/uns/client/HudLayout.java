package dev.uns.client;

/** Shared screen-space positioning for the live HUD and its editor. */
public final class HudLayout {
    public record Bounds(int x,int y,int width,int height) {
        boolean contains(double px,double py) {
            return px>=x && py>=y && px<x+width && py<y+height;
        }
    }
    private static final int MARGIN=8;
    public static Bounds bounds(int index,int screenW,int screenH,int baseW,int baseH) {
        float initial=Math.min(1f,Math.min(screenW*.43f/baseW,screenH*.40f/baseH));
        // Keep the inventory overlay at the same scale regardless of how many rows are populated.
        if(index==9) initial=Math.min(1f,Math.min(Math.max(80,screenW/2-112)/(float)baseW,
            (screenH-16f)/SackValueHud.fullHeight()));
        // Reserve room for the full 100% to 300% drill warning range.
        if(index==10) initial=Math.min(1f,Math.min((screenW-16f)/(3f*baseW),(screenH-16f)/(3f*baseH)));
        float scale=Math.min(initial*UnsClient.STATS.hudScale(index),
            Math.min(Math.max(1,screenW-2*MARGIN)/(float)baseW,Math.max(1,screenH-2*MARGIN)/(float)baseH));
        int w=Math.max(1,Math.round(baseW*scale)),h=Math.max(1,Math.round(baseH*scale));
        int travelX=Math.max(0,screenW-w-2*MARGIN),travelY=Math.max(0,screenH-h-2*MARGIN);
        int x,y;
        if(UnsClient.STATS.hasHudPosition(index)) {
            x=MARGIN+Math.round(travelX*UnsClient.STATS.hudPosition(index,true));
            y=MARGIN+Math.round(travelY*UnsClient.STATS.hudPosition(index,false));
        } else {
            if(index==3 || index==4) {
                x=screenW/2+(index==3?-w:0);
                y=screenH-48;
                return new Bounds(x,y,w,h);
            }
            if(index>=18 && index<=20) {
                int edge=screenW/2+94,room=screenW-edge-MARGIN;
                boolean split=room>=2*w+2;
                int row=index==18?(split?1:2):index==19 && !split?1:0;
                x=edge+(split && index==19?w+2:0);
                y=screenH-5-(h+1)*(row+1);
                return new Bounds(Math.min(x,screenW-MARGIN-w),y,w,h);
            }
            if(index==28) return new Bounds((screenW-w)/2,Math.min(MARGIN+travelY,MARGIN+36),w,h);
            if(index==31) return new Bounds(MARGIN,Math.max(MARGIN,(screenH-h)/2),w,h);
            if(index==32) return new Bounds(Math.max(MARGIN,screenW-w-MARGIN),Math.max(MARGIN,(screenH-h)/2),w,h);
            if(index==29 || index==30) return new Bounds((screenW-w)/2,Math.min(MARGIN+travelY,MARGIN+(index==29?72:108)),w,h);
            if(index==24 || index==34) return new Bounds(screenW-w-MARGIN,MARGIN,w,h);
            if(index==25) return new Bounds(MARGIN,MARGIN,w,h);
            if(index==27) return new Bounds(MARGIN,Math.min(MARGIN+travelY,Math.min(144,Math.round(screenH*.40f))+MARGIN+5),w,h);
            if(index==26) return new Bounds(MARGIN,Math.min(MARGIN+travelY,Math.round(screenH*.42f)+MARGIN),w,h);
            if(index==22 || index==23) return new Bounds(index==22?MARGIN:screenW-w-MARGIN,MARGIN,w,h);
            if(index==5) return new Bounds((screenW-w)/2,Math.max(MARGIN,screenH-56-h),w,h);
            if(index==6) return new Bounds(Math.max(MARGIN,screenW-w-MARGIN),Math.max(MARGIN,screenH-h-MARGIN),w,h);
            if(index==16) return new Bounds(Math.max(MARGIN,screenW-w-MARGIN),Math.max(MARGIN,(screenH-h)/2),w,h);
            if(index==10) {
                int cards=HudLayout.bounds(6,screenW,screenH,DropAlerts.previewWidth(),DropAlerts.previewHeight()).height();
                return new Bounds(screenW-w-MARGIN,Math.max(MARGIN,screenH-h-cards-2*MARGIN),w,h);
            }
            if(index==9) return new Bounds(Math.max(MARGIN,Math.min(screenW-w-MARGIN,screenW/2+104)),
                Math.max(MARGIN,(screenH-h)/2),w,h);
            if(index==7 || index==8) {
                int split=Math.round(screenH*.37f);
                int top=index==8?split-h-4:split+4;
                return new Bounds((screenW-w)/2,Math.clamp(top,MARGIN,MARGIN+travelY),w,h);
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


