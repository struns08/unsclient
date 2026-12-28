package dev.uns.client;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.IntConsumer;

/**
 * Uns design system: palette, typography helpers and the interactive controls shared by the
 * dashboard, its dialogs and the HUD editor. Everything draws into a {@link SmoothCanvas}.
 */
final class Ui {
    // Surfaces, darkest to lightest.
    static final int BG=0xff050608, SIDE=0xff08090c, PANEL=0xff090b0d, CARD=0xff0c0f12, CARD_HI=0xff14181c,
        FIELD=0xff07090b, BORDER=0xff262b31, BORDER_HI=0xff41484f;
    // Text.
    static final int TEXT=0xfff0eff7, MUTED=0xffa4a6ba, DIM=0xff74778c, ON_ACCENT=0xff171522;
    // Status colors.
    static final int OK=0xff5fe0b8, WARN=0xfff4b663, BAD=0xffdf8067;
    // Accent themes: {primary, secondary}. The first one is Uns' signature lavender + cyan.
    static final int[][] THEMES={{0xffa987f5,0xff62c5d5},{0xff62c5d5,0xffa987f5},{0xff5fe0b8,0xff81a8ff},{0xffff78d4,0xffb995ff}};
    static final String[] THEME_NAMES={"Lavender","Cyan","Mint","Rose"};
    static final int DEFAULT_THEME=3;
    static int ACCENT=THEMES[DEFAULT_THEME][0], ACCENT2=THEMES[DEFAULT_THEME][1];
    static void theme(int index) {
        int[] t=THEMES[Math.max(0,Math.min(THEMES.length-1,index))];
        ACCENT=t[0];ACCENT2=t[1];
    }
    /** Height of one line of text relative to its font size. */
    static final float LH=1.28f;

    record Hit(float x,float y,float w,float h,Runnable action) {
        boolean contains(double a,double b) { return a>=x && a<x+w && b>=y && b<y+h; }
    }
    record Drag(float x,float w,Consumer<Float> set) {}
    enum Kind { PRIMARY, SECONDARY, GHOST }

    final SmoothCanvas g;
    final List<Hit> hits=new ArrayList<>();
    private final Map<String,Float> anims=new HashMap<>();
    double mx=-1000,my=-1000;
    float offX,offY,dt=.016f;
    private float vx0=-1e9f,vy0=-1e9f,vx1=1e9f,vy1=1e9f;
    boolean blocked,busy,motion=true;
    Drag drag;
    String dragId="";

    Ui(SmoothCanvas g) { this.g=g; }

    // ---- colors ------------------------------------------------------------------------
    static int mix(int a,int b,float t) { return SmoothCanvas.lerp(a,b,t); }
    static int alpha(int c,float a) { return (c&0xffffff)|(Math.round(Math.max(0,Math.min(1,a))*255)<<24); }
    static int tint(int base,int color,float amount) { return mix(base,0xff000000|color,amount); }

    // ---- frame state -------------------------------------------------------------------
    void begin(float dt,boolean motion) {
        this.dt=dt;this.motion=motion;busy=false;hits.clear();
        offX=offY=0;vx0=vy0=-1e9f;vx1=vy1=1e9f;blocked=false;
    }
    float anim(String key,float target,float speed) {
        Float cur=anims.get(key);
        float v=cur==null?target:cur;
        if(!motion) v=target;
        else {
            v+=(target-v)*Math.min(1,dt*speed);
            if(Math.abs(target-v)<.004f) v=target; else busy=true;
        }
        anims.put(key,v);
        return v;
    }
    void put(String key,float value) { anims.put(key,value); }
    void origin(float ox,float oy) { g.pose().pushMatrix();g.pose().translate(ox,oy);offX+=ox;offY+=oy; }
    void endOrigin(float ox,float oy) { g.pose().popMatrix();offX-=ox;offY-=oy; }
    /** Restricts drawing and hit testing to a rectangle given in the current local space. */
    void viewport(float x,float y,float w,float h) {
        g.clip(x,y,w,h);
        vx0=x+offX;vy0=y+offY;vx1=x+w+offX;vy1=y+h+offY;
    }
    void endViewport() { g.unclip();vx0=vy0=-1e9f;vx1=vy1=1e9f; }
    float viewTop() { return vy0; }
    float viewBottom() { return vy1; }
    boolean visible(float x,float y,float w,float h) {
        return x+offX<vx1 && x+offX+w>vx0 && y+offY<vy1 && y+offY+h>vy0;
    }

    boolean hovered(float x,float y,float w,float h) {
        if(blocked) return false;
        float sx=x+offX,sy=y+offY;
        return mx>=Math.max(sx,vx0) && mx<Math.min(sx+w,vx1) && my>=Math.max(sy,vy0) && my<Math.min(sy+h,vy1);
    }
    float hover(String id,float x,float y,float w,float h) { return anim("h:"+id,hovered(x,y,w,h)?1:0,18); }
    void hit(float x,float y,float w,float h,Runnable action) {
        if(blocked) return;
        float l=Math.max(x+offX,vx0),t=Math.max(y+offY,vy0),r=Math.min(x+w+offX,vx1),b=Math.min(y+h+offY,vy1);
        if(r>l && b>t) hits.add(new Hit(l,t,r-l,b-t,action));
    }
    /** Hit in absolute window coordinates, ignoring any viewport (used by modal backdrops). */
    void rawHit(float x,float y,float w,float h,Runnable action) { hits.add(new Hit(x,y,w,h,action)); }
    int topHit() {
        for(int i=hits.size()-1;i>=0;i--) if(hits.get(i).contains(mx,my)) return i;
        return -1;
    }
    void dragTo(double x) {
        if(drag!=null) drag.set().accept((float)Math.max(0,Math.min(1,(x-drag.x())/drag.w())));
    }

    // ---- text --------------------------------------------------------------------------
    float width(String s,float size,boolean bold) { return g.textWidth(s,size,bold); }
    void text(String s,float x,float y,float size,int color,boolean bold) { g.text(s,x,y,size,color,bold); }
    String fit(String s,float size,boolean bold,float max) {
        if(width(s,size,bold)<=max) return s;
        while(!s.isEmpty() && width(s+"...",size,bold)>max) s=s.substring(0,s.length()-1);
        return s+"...";
    }
    void clipped(String s,float x,float y,float max,float size,int color,boolean bold) {
        text(fit(s,size,bold,Math.max(0,max)),x,y,size,color,bold);
    }
    void right(String s,float rx,float y,float size,int color,boolean bold) {
        text(s,rx-width(s,size,bold),y,size,color,bold);
    }
    void center(String s,float cx,float y,float size,int color,boolean bold) {
        text(s,cx-width(s,size,bold)/2,y,size,color,bold);
    }
    /** Small tracked-out uppercase label used for section captions. */
    void caps(String s,float x,float y,int color) { g.text(s.toUpperCase(java.util.Locale.ROOT),x,y,10.5f,color,true,1.1f); }
    float capsWidth(String s) { return g.textWidth(s.toUpperCase(java.util.Locale.ROOT),10.5f,true,1.1f); }
    /** Wraps text into at most maxLines lines; the final line is ellipsised. Returns lines drawn. */
    int wrap(String s,float x,float y,float w,float size,int color,float lineHeight,int maxLines) {
        List<String> lines=new ArrayList<>();
        String line="";
        for(String word:s.split(" ")) {
            String next=line.isEmpty()?word:line+" "+word;
            if(!line.isEmpty() && width(next,size,false)>w) {lines.add(line);line=word;}
            else line=next;
        }
        if(!line.isEmpty()) lines.add(line);
        int n=Math.min(maxLines,lines.size());
        for(int i=0;i<n;i++) {
            String l=lines.get(i);
            if(i==n-1 && lines.size()>n) {
                StringBuilder rest=new StringBuilder(l);
                for(int j=n;j<lines.size();j++) rest.append(' ').append(lines.get(j));
                l=rest.toString();
            }
            clipped(l,x,y+i*lineHeight,w,size,color,false);
        }
        return n;
    }
    static float textHeight(float size) { return size*LH; }

    // ---- surfaces ----------------------------------------------------------------------
    void card(float x,float y,float w,float h,float r,int fill,int border) {
        g.round(x,y,w,h,r,fill);
        g.stroke(x,y,w,h,r,1,border);
    }

    // ---- controls ----------------------------------------------------------------------
    void button(String id,float x,float y,float w,float h,String label,Kind kind,boolean active,Runnable action) {
        float hv=hover(id,x,y,w,h);
        float r=Math.min(10,h*.28f);
        float size=h>=34?14:13;
        int textColor;
        switch(kind) {
            case PRIMARY -> {
                g.gradientRound(x,y,w,h,r,mix(mix(ACCENT,0xffffffff,.16f),0xffffffff,hv*.14f),mix(ACCENT,0xffffffff,hv*.10f));
                textColor=ON_ACCENT;
            }
            case GHOST -> {
                if(hv>.01f) g.round(x,y,w,h,r,alpha(0xffffff,.06f*hv));
                textColor=mix(MUTED,TEXT,hv);
            }
            default -> {
                g.round(x,y,w,h,r,mix(CARD,CARD_HI,hv));
                g.stroke(x,y,w,h,r,1,active?ACCENT:mix(BORDER,BORDER_HI,hv));
                textColor=active?ACCENT:TEXT;
            }
        }
        if(label.equals("<") || label.equals(">")) {
            float cx=x+w/2,cy=y+h/2,tip=label.equals("<")?-3:3,back=-tip;
            g.line(cx+back,cy-5,cx+tip,cy,1.8f,textColor);
            g.line(cx+tip,cy,cx+back,cy+5,1.8f,textColor);
        } else if(label.endsWith("  v")) {
            clippedCenter(label.substring(0,label.length()-3),x+(w-24)/2,y+(h-textHeight(size))/2,w-38,size,textColor,true);
            float cy=y+h/2,dy=active?-2:2;
            g.line(x+w-22,cy-dy,x+w-17,cy+dy,1.8f,textColor);
            g.line(x+w-17,cy+dy,x+w-12,cy-dy,1.8f,textColor);
        } else clippedCenter(label,x+w/2,y+(h-textHeight(size))/2,w-14,size,textColor,true);
        hit(x,y,w,h,action);
    }
    private void clippedCenter(String s,float cx,float y,float max,float size,int color,boolean bold) {
        s=fit(s,size,bold,max);
        center(s,cx,y,size,color,bold);
    }
    float buttonWidth(String label,float min) { return Math.max(min,width(label,14,true)+34); }

    /** Draws a switch; the caller owns the hit area. */
    void switchVisual(String id,float x,float y,boolean on) {
        float t=anim("sw:"+id,on?1:0,15);
        g.round(x,y,40,22,11,mix(FIELD,ACCENT,t));
        g.stroke(x,y,40,22,11,1,mix(BORDER_HI,mix(ACCENT,0xffffffff,.2f),t));
        g.round(x+3+18*t,y+3,16,16,8,mix(0xff858a91,0xffffffff,t));
    }

    /** Slider with a gradient fill. Returns nothing; dragging is routed through {@link #dragTo}. */
    void slider(String id,float x,float y,float w,float value,Consumer<Float> set) {
        value=Math.max(0,Math.min(1,value));
        boolean active=drag!=null && dragId.equals(id);
        float hv=Math.max(hover(id,x-8,y-4,w+16,28),active?1:0);
        g.round(x,y+7,w,6,3,BORDER);
        float fill=Math.max(6,w*value);
        g.gradientH(x,y+7,fill,6,3,ACCENT,mix(ACCENT,ACCENT2,.9f));
        float kx=x+w*value,kr=8+1.5f*hv;
        g.round(kx-kr-1.5f,y+10-kr-1.5f,(kr+1.5f)*2,(kr+1.5f)*2,kr+1.5f,alpha(ACCENT,.28f*hv));
        g.round(kx-kr,y+10-kr,kr*2,kr*2,kr,0xfff4f2ff);
        g.round(kx-3,y+7,6,6,3,mix(ACCENT,0xff17191d,.4f));
        float sx=x+offX,sw=w;
        hit(x-8,y-4,w+16,28,()->{
            drag=new Drag(sx,sw,set);dragId=id;dragTo(mx);
        });
    }

    /** Segmented control. Returns its width. */
    float segmented(String id,float x,float y,float h,String[] options,int selected,float minW,IntConsumer change) {
        float size=h>=30?13:12;
        float[] ws=new float[options.length],xs=new float[options.length];
        float total=4;
        for(int i=0;i<options.length;i++) {
            ws[i]=Math.max(minW,width(options[i],size,true)+22);
            xs[i]=total;total+=ws[i];
        }
        total+=4;
        g.round(x,y,total,h,h*.32f,Ui.FIELD);
        g.stroke(x,y,total,h,h*.32f,1,BORDER);
        int sel=Math.max(0,Math.min(options.length-1,selected));
        float px=anim("seg:"+id+":x",xs[sel],16),pw=anim("seg:"+id+":w",ws[sel],16);
        g.round(x+px,y+3,pw,h-6,(h-6)*.3f,mix(FIELD,ACCENT,.24f));
        g.stroke(x+px,y+3,pw,h-6,(h-6)*.3f,1,alpha(ACCENT,.55f));
        for(int i=0;i<options.length;i++) {
            float hv=hover(id+i,x+xs[i],y+3,ws[i],h-6);
            int c=i==sel?TEXT:mix(MUTED,TEXT,hv);
            center(options[i],x+xs[i]+ws[i]/2,y+(h-textHeight(size))/2,size,c,true);
            int choice=i;
            hit(x+xs[i],y,ws[i],h,()->change.accept(choice));
        }
        return total;
    }
    float segmentedWidth(String[] options,float h,float minW) {
        float size=h>=30?13:12,total=8;
        for(String o:options) total+=Math.max(minW,width(o,size,true)+22);
        return total;
    }

    /** Small pill label. Returns its width. */
    float chip(float x,float y,String label,int color) {
        float w=capsWidth(label)+18;
        g.round(x,y,w,22,11,mix(CARD,color,.16f));
        g.stroke(x,y,w,22,11,1,alpha(color,.35f));
        caps(label,x+9,y+(22-textHeight(10.5f))/2,color);
        return w;
    }
    void dot(float cx,float cy,float r,int color) { g.round(cx-r,cy-r,r*2,r*2,r,color); }

    void tooltip(String s,float x,float y) {
        float w=width(s,12,true)+20;
        g.shadow(x,y,w,26,8,5,26);
        g.round(x,y,w,26,8,0xff08090c);
        g.stroke(x,y,w,26,8,1,BORDER_HI);
        text(s,x+10,y+(26-textHeight(12))/2,12,TEXT,true);
    }

    void scrollbar(float x,float y,float h,float scroll,float max) {
        if(max<=0) return;
        float thumb=Math.max(30,h*h/(h+max));
        g.round(x,y,4,h,2,alpha(0xffffff,.05f));
        g.round(x,y+(h-thumb)*scroll/max,4,thumb,2,alpha(ACCENT,.6f));
    }

    // ---- icons -------------------------------------------------------------------------
    private void ln(float x1,float y1,float x2,float y2,int c) { g.line(x1,y1,x2,y2,1.7f,c); }
    private void rg(float cx,float cy,float r,int c) { g.arc(cx,cy,r+.8f,Math.max(0,r-.8f),0,360,c); }
    private void poly(int c,float... p) {
        for(int i=0;i<p.length;i+=2) {
            int j=(i+2)%p.length;
            ln(p[i],p[i+1],p[j],p[j+1],c);
        }
    }
    void icon(String kind,float x,float y,float s,int c) {
        g.pose().pushMatrix();g.pose().translate(x,y);g.pose().scale(s/20,s/20);
        switch(kind) {
            case "peter" -> {
                // Tiny native portrait: no external texture or bundled image dependency.
                int skin=0xffffd2af,ink=0xff382c27;
                g.round(1,13,18,7,3,0xfff4f3ea);
                g.fill(3,18,14,2,0xff467e41);
                g.round(3,1,14,16,6,ink);
                g.round(3.7f,2,12.6f,14,5.5f,skin);
                g.round(3,1,14,5,2,0xff725031);
                g.fill(5,4,10,3,skin);
                g.round(2.3f,7,2.4f,4,1.2f,skin);
                g.round(15.3f,7,2.4f,4,1.2f,skin);
                g.round(4.5f,6.2f,5,4,1.5f,0xffffffff);
                g.round(10,6.2f,5,4,1.5f,0xffffffff);
                g.stroke(4.5f,6.2f,5,4,1.5f,.55f,ink);
                g.stroke(10,6.2f,5,4,1.5f,.55f,ink);
                g.line(9.3f,7.4f,10.2f,7.4f,.55f,ink);
                g.fill(7.2f,7.3f,.8f,1.2f,ink);g.fill(12,7.3f,.8f,1.2f,ink);
                g.round(9,9,3,2.5f,1.1f,skin);
                g.line(7,12,12.6f,12,.6f,ink);
                g.arc(9,14.2f,1.6f,1.1f,70,210,0xffb97e65);
                g.arc(11.3f,14.2f,1.6f,1.1f,70,210,0xffb97e65);
                g.line(7,16,9.7f,18,.6f,0xffbebeb4);
                g.line(13,16,10.3f,18,.6f,0xffbebeb4);
            }

            case "user" -> {rg(10,6.5f,3.6f,c);ln(3.5f,17.5f,4.6f,14,c);ln(4.6f,14,15.4f,14,c);ln(15.4f,14,16.5f,17.5f,c);}
            case "grid" -> {
                for(int a=0;a<2;a++) for(int b=0;b<2;b++) g.stroke(2.5f+a*8,2.5f+b*8,7,7,2,1.6f,c);
            }
            case "hud" -> {g.stroke(2,3.5f,16,13,3,1.6f,c);g.round(5,7,5,3,1.2f,c);g.round(5,12,9,2,1,alpha(c,.7f));}
            case "globe" -> {
                rg(10,10,7.6f,c);ln(2.4f,10,17.6f,10,c);
                g.pose().pushMatrix();g.pose().translate(10,10);g.pose().scale(.46f,1);rg(0,0,7.6f,c);g.pose().popMatrix();
            }
            case "gear" -> {
                rg(10,10,5.2f,c);rg(10,10,2,c);
                for(int i=0;i<8;i++) {
                    double a=i*Math.PI/4;
                    g.line(10+(float)Math.cos(a)*5.8f,10+(float)Math.sin(a)*5.8f,10+(float)Math.cos(a)*8.4f,10+(float)Math.sin(a)*8.4f,2.2f,c);
                }
            }
            case "search" -> {rg(8.5f,8.5f,5.2f,c);ln(12.4f,12.4f,17.5f,17.5f,c);}
            case "power" -> {g.arc(10,11,7,5.4f,40,280,c);ln(10,2.5f,10,10,c);}
            case "cube" -> {poly(c,10,2,17.5f,6,17.5f,14,10,18,2.5f,14,2.5f,6);ln(2.5f,6,10,10,c);ln(10,10,17.5f,6,c);ln(10,10,10,18,c);}
            case "up" -> {ln(10,17,10,3.5f,c);ln(4.5f,8.5f,10,3,c);ln(10,3,15.5f,8.5f,c);}
            case "flag" -> {ln(4.5f,18,4.5f,2.5f,c);poly(c,4.5f,3.5f,16,3.5f,13,7.5f,16,11.5f,4.5f,11.5f);}
            case "warning" -> {poly(c,10,2.5f,18.5f,17,1.5f,17);ln(10,8,10,12.5f,c);g.round(9,14,2,2,1,c);}
            case "pin" -> {rg(10,8,5,c);ln(5.8f,11.5f,10,18.5f,c);ln(10,18.5f,14.2f,11.5f,c);g.round(8.6f,6.6f,2.8f,2.8f,1.4f,c);}
            case "clock" -> {rg(10,10,7.6f,c);ln(10,5,10,10,c);ln(10,10,13.5f,12,c);}
            case "map" -> {poly(c,2.5f,5,7.5f,3,12.5f,5,17.5f,3,17.5f,15,12.5f,17,7.5f,15,2.5f,17);ln(7.5f,3,7.5f,15,c);ln(12.5f,5,12.5f,17,c);}
            case "bolt" -> poly(c,11.5f,2,4.5f,11,9.5f,11,8.5f,18,15.5f,8.5f,10.5f,8.5f);
            case "cursor" -> {poly(c,4,3,4,16,7.6f,12.8f,10,18,12.4f,17,10,11.8f,15,11.5f);}
            case "wand" -> {ln(4,16,13,7,c);ln(14.5f,2.5f,14.5f,6.5f,c);ln(12.5f,4.5f,16.5f,4.5f,c);ln(16.5f,10,16.5f,13,c);ln(15,11.5f,18,11.5f,c);}
            case "sparkle" -> {ln(10,2,10,18,c);ln(2,10,18,10,c);ln(5,5,15,15,alpha(c,.55f));ln(15,5,5,15,alpha(c,.55f));}
            case "eye" -> {
                g.pose().pushMatrix();g.pose().translate(10,10);g.pose().scale(1,.6f);rg(0,0,8,c);g.pose().popMatrix();
                rg(10,10,2.6f,c);
            }
            case "bar" -> {g.round(3,11,3.6f,6,1,c);g.round(8.2f,6,3.6f,11,1,c);g.round(13.4f,3,3.6f,14,1,c);}
            case "star" -> poly(c,10,2,12.4f,7.4f,18.2f,7.8f,13.7f,11.6f,15.2f,17.4f,10,14.2f,4.8f,17.4f,6.3f,11.6f,1.8f,7.8f,7.6f,7.4f);
            case "bell" -> {g.arc(10,9,6,4.4f,270,180,c);ln(4,9.5f,4,13,c);ln(16,9.5f,16,13,c);ln(2.8f,14.5f,17.2f,14.5f,c);ln(8,17.5f,12,17.5f,c);ln(10,2,10,3.4f,c);}
            case "target" -> {rg(10,10,7.4f,c);rg(10,10,3.6f,c);g.round(9,9,2,2,1,c);}
            case "flame" -> {poly(c,10,2,15,9,15.5f,13.5f,12.5f,17.5f,7.5f,17.5f,4.5f,13.5f,5,9);ln(10,11,10,15,alpha(c,.7f));}
            case "fish" -> {poly(c,3,10,6,6.5f,12.5f,6.5f,16.5f,10,12.5f,13.5f,6,13.5f);ln(3,10,1.5f,7.5f,c);ln(3,10,1.5f,12.5f,c);g.round(7.5f,8.5f,1.4f,1.4f,.7f,c);}
            case "sword" -> {ln(4,16,16,4,c);ln(13,4,16,4,c);ln(16,4,16,7,c);ln(6.5f,10.5f,9.5f,13.5f,c);ln(3,17,5,15,c);}
            case "gem" -> {poly(c,5.5f,3,14.5f,3,18,8,10,18,2,8);ln(2,8,18,8,c);ln(7.5f,3,10,8,alpha(c,.7f));ln(12.5f,3,10,8,alpha(c,.7f));}
            case "calendar" -> {g.stroke(2.5f,4,15,13,2.4f,1.6f,c);ln(6,2.5f,6,6,c);ln(14,2.5f,14,6,c);ln(2.5f,8,17.5f,8,c);g.round(5,10,3,3,1,c);g.round(11,10,3,3,1,c);}
            case "anvil" -> {poly(c,3,12,7,12,9,8,15,8,17,11,14,13,7,13,6,16,3,16);ln(9,8,9,5,c);ln(9,5,14,5,c);ln(14,5,14,8,c);}
            case "palette" -> {rg(10,10,7.6f,c);g.round(6,7,2.4f,2.4f,1.2f,c);g.round(10,5.2f,2.4f,2.4f,1.2f,c);g.round(13,8.6f,2.4f,2.4f,1.2f,c);}
            case "keyboard" -> {g.stroke(1.8f,4.5f,16.4f,11,3,1.6f,c);for(int i=0;i<3;i++) g.round(5+i*3.6f,8,2,1.8f,.8f,c);g.round(6,11.6f,8,1.8f,.8f,c);}
            case "sliders" -> {ln(3,6,17,6,c);ln(3,14,17,14,c);g.round(5,3.6f,4.6f,4.6f,2.3f,c);g.round(11,11.6f,4.6f,4.6f,2.3f,c);}
            case "close" -> {ln(5,5,15,15,c);ln(15,5,5,15,c);}
            case "check" -> {ln(4,10.5f,8.4f,15,c);ln(8.4f,15,16,5.5f,c);}
            case "info" -> {rg(10,10,7.6f,c);ln(10,9,10,14,c);g.round(9,5.4f,2,2,1,c);}
            case "refresh" -> {g.arc(10,10,7,5.4f,20,280,c);ln(14.5f,2.8f,14.8f,6.8f,c);ln(14.8f,6.8f,10.8f,6.6f,c);}
            case "chevron" -> {ln(7,4,13,10,c);ln(13,10,7,16,c);}
            case "layers" -> {poly(c,10,3,17.5f,7,10,11,2.5f,7);ln(2.5f,10.5f,10,14.5f,c);ln(10,14.5f,17.5f,10.5f,c);}
            default -> g.round(7,7,6,6,3,c);
        }
        g.pose().popMatrix();
    }

    /** Rounded icon tile used by cards and dialog headers. */
    void iconTile(float x,float y,float size,String icon,int color,boolean lit) {
        float r=size*.3f;
        g.round(x,y,size,size,r,mix(CARD,color,lit?.20f:.07f));
        g.stroke(x,y,size,size,r,1,alpha(color,lit?.40f:.16f));
        icon(icon,x+size*.2f,y+size*.2f,size*.6f,lit?color:mix(DIM,color,.35f));
    }

    /** Uns monogram: a faceted diamond with a cyan core. */
    void mark(float x,float y,float size) {
        float r=size*.3f;
        g.gradientRound(x,y,size,size,r,mix(0xff181a1d,ACCENT,.35f),mix(0xff08090c,ACCENT2,.28f));
        g.stroke(x,y,size,size,r,1,alpha(ACCENT,.55f));
        float c=size/2,d=size*.27f;
        int line=0xfff3f0ff;
        g.line(x+c,y+c-d,x+c+d,y+c,2.2f,line);g.line(x+c+d,y+c,x+c,y+c+d,2.2f,line);
        g.line(x+c,y+c+d,x+c-d,y+c,2.2f,line);g.line(x+c-d,y+c,x+c,y+c-d,2.2f,line);
        g.round(x+c-size*.07f,y+c-size*.07f,size*.14f,size*.14f,size*.07f,ACCENT2);
    }
}
