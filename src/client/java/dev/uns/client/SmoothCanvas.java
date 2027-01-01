package dev.uns.client;

import java.io.*;
import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.LinkedHashMap;

/** CPU canvas for the dashboard. No desktop windowing toolkit is initialized. */
final class SmoothCanvas {
    private static final FontAtlas REG=FontAtlas.load("SpaceGrotesk-Medium");
    private static final FontAtlas BOLD=FontAtlas.load("SpaceGrotesk-Bold");
    private int[] pixels;
    private int width,height;
    private State state;
    private final ArrayDeque<State> stack=new ArrayDeque<>();
    private final ArrayDeque<int[]> clips=new ArrayDeque<>();
    private final Pose pose=new Pose();
    // Cache coverage, not colored text: hover/theme changes reuse the same sharp glyphs.
    // Bound by bytes so resizing the dashboard cannot retain unlimited font sizes.
    private final LinkedHashMap<GlyphKey,RasterGlyph> glyphCache=new LinkedHashMap<>(256,.75f,true);
    private int glyphCacheBytes;
    private static final int GLYPH_CACHE_LIMIT=4*1024*1024;

    private static final class State {
        float sx,sy,tx,ty;
        int l,t,r,b;
        State(float sx,float sy,float tx,float ty,int l,int t,int r,int b) {
            this.sx=sx;this.sy=sy;this.tx=tx;this.ty=ty;this.l=l;this.t=t;this.r=r;this.b=b;
        }
        State copy() { return new State(sx,sy,tx,ty,l,t,r,b); }
    }
    void begin(int[] pixels,int width,int height,float density) {
        this.pixels=pixels;this.width=width;this.height=height;
        Arrays.fill(pixels,0);
        state=new State(density,density,0,0,0,0,width,height);
        stack.clear();clips.clear();
    }
    void end() { pixels=null; }
    Pose pose() { return pose; }
    final class Pose {
        void pushMatrix() { stack.push(state);state=state.copy(); }
        void popMatrix() { state=stack.pop(); }
        void translate(float x,float y) { state.tx+=x*state.sx;state.ty+=y*state.sy; }
        void scale(float x,float y) { state.sx*=x;state.sy*=y; }
    }
    private float x(float x) { return state.tx+x*state.sx; }
    private float y(float y) { return state.ty+y*state.sy; }
    void clip(float x,float y,float w,float h) {
        clips.push(new int[]{state.l,state.t,state.r,state.b});
        state.l=Math.max(state.l,(int)Math.ceil(x(x)));
        state.t=Math.max(state.t,(int)Math.ceil(y(y)));
        state.r=Math.min(state.r,(int)Math.floor(x(x+w)));
        state.b=Math.min(state.b,(int)Math.floor(y(y+h)));
    }
    void unclip() {
        int[] c=clips.poll();
        if(c!=null) {state.l=c[0];state.t=c[1];state.r=c[2];state.b=c[3];}
    }
    private void pixel(int px,int py,int color,float coverage) {
        if(px<state.l || px>=state.r || py<state.t || py>=state.b || coverage<=0) return;
        int a=Math.min(255,Math.round((color>>>24)*Math.min(1,coverage)));
        if(a==0) return;
        int index=py*width+px;
        if(a==255) {pixels[index]=color|0xff000000;return;}
        int dst=pixels[index], da=dst>>>24;
        if(da==0) { pixels[index]=(a<<24)|(color&0xffffff);return; }
        int outA=a+(da*(255-a)+127)/255;
        int weight=(da*(255-a)+127)/255;
        int r=(((color>>16)&255)*a+((dst>>16)&255)*weight+outA/2)/outA;
        int g=(((color>>8)&255)*a+((dst>>8)&255)*weight+outA/2)/outA;
        int b=((color&255)*a+(dst&255)*weight+outA/2)/outA;
        pixels[index]=(outA<<24)|(r<<16)|(g<<8)|b;
    }
    private void span(int row,float left,float right,int color,float alpha) {
        if(row<state.t || row>=state.b || right<=left || alpha<=0) return;
        int a=Math.max(state.l,(int)Math.floor(left)), b=Math.min(state.r,(int)Math.ceil(right));
        if(a>=b) return;
        if(a==b-1) {pixel(a,row,color,(Math.min(right,a+1)-Math.max(left,a))*alpha);return;}
        pixel(a,row,color,(Math.min(right,a+1)-Math.max(left,a))*alpha);
        pixel(b-1,row,color,(Math.min(right,b)-Math.max(left,b-1))*alpha);
        if(b-a<=2) return;
        if((color>>>24)==255 && alpha>=1) Arrays.fill(pixels,row*width+a+1,row*width+b-1,color);
        else for(int i=a+1;i<b-1;i++) pixel(i,row,color,alpha);
    }
    void fill(float x,float y,float w,float h,int color) {
        if(w<=0 || h<=0) return;
        float l=x(x),r=x(x+w),t=y(y),b=y(y+h);
        for(int row=Math.max(state.t,(int)Math.floor(t));row<Math.min(state.b,(int)Math.ceil(b));row++)
            span(row,l,r,color,Math.min(row+1,b)-Math.max(row,t));
    }
    void round(float x,float y,float w,float h,float radius,int color) { rounded(x,y,w,h,radius,color,color); }
    void gradientRound(float x,float y,float w,float h,float r,int top,int bottom) { rounded(x,y,w,h,r,top,bottom); }
    private static int mix(int a,int b,float t) {
        int r=Math.round(((a>>16)&255)*(1-t)+((b>>16)&255)*t);
        int g=Math.round(((a>>8)&255)*(1-t)+((b>>8)&255)*t);
        int bl=Math.round((a&255)*(1-t)+(b&255)*t);
        return (a&0xff000000)|(r<<16)|(g<<8)|bl;
    }
    private void rounded(float x,float y,float w,float h,float radius,int top,int bottom) {
        if(w<=0 || h<=0) return;
        float l=x(x),r=x(x+w),t=y(y),b=y(y+h);
        float rad=Math.min(Math.min(r-l,b-t)/2,Math.max(0,radius*state.sx));
        for(int row=Math.max(state.t,(int)Math.floor(t));row<Math.min(state.b,(int)Math.ceil(b));row++) {
            float center=row+.5f, dy=Math.max(0,Math.max(t+rad-center,center-(b-rad)));
            float inset=rad==0?0:rad-(float)Math.sqrt(Math.max(0,rad*rad-dy*dy));
            float coverage=Math.min(row+1,b)-Math.max(row,t);
            int c=top==bottom?top:mix(top,bottom,Math.max(0,Math.min(1,(center-t)/(b-t))));
            span(row,l+inset,r-inset,c,coverage);
        }
    }
    void line(float x1,float y1,float x2,float y2,float thickness,int color) {
        float ax=x(x1),ay=y(y1),bx=x(x2),by=y(y2),rad=thickness*state.sx/2;
        float dx=bx-ax,dy=by-ay,len=dx*dx+dy*dy;
        for(int py=Math.max(state.t,(int)Math.floor(Math.min(ay,by)-rad-1));py<Math.min(state.b,(int)Math.ceil(Math.max(ay,by)+rad+1));py++)
            for(int px=Math.max(state.l,(int)Math.floor(Math.min(ax,bx)-rad-1));px<Math.min(state.r,(int)Math.ceil(Math.max(ax,bx)+rad+1));px++) {
                float u=px+.5f-ax,v=py+.5f-ay,k=len==0?0:Math.max(0,Math.min(1,(u*dx+v*dy)/len));
                float d=(float)Math.sqrt((u-k*dx)*(u-k*dx)+(v-k*dy)*(v-k*dy));
                pixel(px,py,color,rad+.5f-d);
            }
    }
    void arc(float cx,float cy,float radius,float inner,float start,float extent,int color) {
        float ax=x(cx),ay=y(cy),rx=radius*state.sx,ry=radius*state.sy;
        float density=Math.min(state.sx,state.sy);
        for(int py=Math.max(state.t,(int)Math.floor(ay-ry-1));py<Math.min(state.b,(int)Math.ceil(ay+ry+1));py++)
            for(int px=Math.max(state.l,(int)Math.floor(ax-rx-1));px<Math.min(state.r,(int)Math.ceil(ax+rx+1));px++) {
                float dx=(px+.5f-ax)/state.sx,dy=(py+.5f-ay)/state.sy,d=(float)Math.sqrt(dx*dx+dy*dy);
                float coverage=Math.min((radius-d)*density+.5f,(d-inner)*density+.5f);
                if(coverage<=0) continue;
                if(extent<359.99f) {
                    double angle=(Math.toDegrees(Math.atan2(dx,-dy))-start+720)%360;
                    if(angle>extent) continue;
                }
                pixel(px,py,color,coverage);
            }
    }
    void chart(float[] xs,float[] ys,float baseline,int color) {
        // Draw the translucent area once per column, then the smooth line.
        for(int i=1;i<xs.length;i++) {
            float left=x(xs[i-1]),right=x(xs[i]),a=y(ys[i-1]),b=y(ys[i]),bottom=y(baseline);
            for(int px=Math.max(state.l,(int)Math.floor(left));px<Math.min(state.r,(int)Math.ceil(right));px++) {
                float u=Math.max(0,Math.min(1,(px+.5f-left)/(right-left))),s=u*u*(3-2*u),yy=a+(b-a)*s;
                for(int py=Math.max(state.t,(int)Math.floor(yy));py<Math.min(state.b,(int)Math.ceil(bottom));py++)
                    pixel(px,py,(color&0xffffff)|0x22000000,Math.min(1,py+1-yy));
            }
            float px=xs[i-1],py=ys[i-1];
            for(int j=1;j<=8;j++) {
                float u=j/8f,s=u*u*(3-2*u),nx=xs[i-1]+(xs[i]-xs[i-1])*u,ny=ys[i-1]+(ys[i]-ys[i-1])*s;
                line(px,py,nx,ny,2,color);px=nx;py=ny;
            }
        }
    }

    // ---- Uns design-system primitives -------------------------------------------------
    static int lerp(int a,int b,float t) {
        t=Math.max(0,Math.min(1,t));
        int aa=Math.round((a>>>24)*(1-t)+(b>>>24)*t);
        int r=Math.round(((a>>16)&255)*(1-t)+((b>>16)&255)*t);
        int g=Math.round(((a>>8)&255)*(1-t)+((b>>8)&255)*t);
        int bl=Math.round((a&255)*(1-t)+(b&255)*t);
        return (aa<<24)|(r<<16)|(g<<8)|bl;
    }
    /** Anti-aliased rounded outline drawn inside the given rectangle. */
    void stroke(float x,float y,float w,float h,float radius,float thickness,int color) {
        if(w<=0 || h<=0 || thickness<=0) return;
        float l=x(x),r=x(x+w),t=y(y),b=y(y+h),tt=thickness*state.sx;
        float rad=Math.min(Math.min(r-l,b-t)/2,Math.max(0,radius*state.sx));
        float irad=Math.max(0,rad-tt),il=l+tt,ir=r-tt,it=t+tt,ib=b-tt;
        for(int row=Math.max(state.t,(int)Math.floor(t));row<Math.min(state.b,(int)Math.ceil(b));row++) {
            float center=row+.5f;
            float cov=Math.min(row+1,b)-Math.max(row,t);
            float dy=Math.max(0,Math.max(t+rad-center,center-(b-rad)));
            float inset=rad==0?0:rad-(float)Math.sqrt(Math.max(0,rad*rad-dy*dy));
            float oL=l+inset,oR=r-inset;
            float band=Math.max(0,Math.min(row+1,it)-Math.max(row,t))+Math.max(0,Math.min(row+1,b)-Math.max(row,ib));
            float mid=Math.max(0,Math.min(row+1,ib)-Math.max(row,it));
            if(il>=ir || it>=ib) {span(row,oL,oR,color,cov);continue;}
            if(band>0) span(row,oL,oR,color,Math.min(1,band));
            if(mid>0) {
                float idy=Math.max(0,Math.max(it+irad-center,center-(ib-irad)));
                float iinset=irad==0?0:irad-(float)Math.sqrt(Math.max(0,irad*irad-idy*idy));
                float iL=il+iinset,iR=ir-iinset;
                span(row,oL,Math.min(iL,oR),color,mid);
                span(row,Math.max(iR,oL),oR,color,mid);
            }
        }
    }
    /** Soft drop shadow made of fading outlines, cheap compared with blurred fills. */
    void shadow(float x,float y,float w,float h,float radius,int spread,int maxAlpha) {
        for(int i=spread;i>=1;i--) {
            float fall=1f-(i-1f)/spread;
            int a=Math.round(maxAlpha*fall*fall);
            if(a>0) stroke(x-i,y-i+spread*.35f,w+2*i,h+2*i,radius+i,1.2f,a<<24);
        }
    }
    /** Horizontal gradient inside a rounded rectangle. */
    void gradientH(float x,float y,float w,float h,float radius,int left,int right) {
        if(w<=0 || h<=0) return;
        float l=x(x),r=x(x+w),t=y(y),b=y(y+h);
        float rad=Math.min(Math.min(r-l,b-t)/2,Math.max(0,radius*state.sx));
        for(int row=Math.max(state.t,(int)Math.floor(t));row<Math.min(state.b,(int)Math.ceil(b));row++) {
            float center=row+.5f,dy=Math.max(0,Math.max(t+rad-center,center-(b-rad)));
            float inset=rad==0?0:rad-(float)Math.sqrt(Math.max(0,rad*rad-dy*dy));
            float cov=Math.min(row+1,b)-Math.max(row,t),sl=l+inset,sr=r-inset;
            int a=Math.max(state.l,(int)Math.floor(sl)),e=Math.min(state.r,(int)Math.ceil(sr));
            for(int px=a;px<e;px++) {
                float c=Math.min(sr,px+1)-Math.max(sl,px);
                if(c>0) pixel(px,row,lerp(left,right,(px+.5f-l)/(r-l)),c*cov);
            }
        }
    }
    /** Multiplies the whole clip area with a translucent colour, keeping transparent corners. */
    void overlay(int color) {
        int a=color>>>24;
        if(a==0 || pixels==null) return;
        int cr=(color>>16)&255,cg=(color>>8)&255,cb=color&255,ia=255-a;
        for(int py=Math.max(0,state.t);py<Math.min(height,state.b);py++)
            for(int px=Math.max(0,state.l);px<Math.min(width,state.r);px++) {
                int i=py*width+px,d=pixels[i],da=d>>>24;
                if(da==0) continue;
                int r=(((d>>16)&255)*ia+cr*a+127)/255,g=(((d>>8)&255)*ia+cg*a+127)/255,bl=((d&255)*ia+cb*a+127)/255;
                pixels[i]=(da<<24)|(r<<16)|(g<<8)|bl;
            }
    }
    /** Monotone smooth area chart with a fading gradient fill and a crisp line. */
    void areaChart(float[] xs,float[] ys,float baseline,int color,float lineWidth) {
        int n=xs.length;
        if(n<2) return;
        float[] m=new float[n];
        for(int i=0;i<n;i++) {
            float s0=i>0?(ys[i]-ys[i-1])/(xs[i]-xs[i-1]):0,s1=i<n-1?(ys[i+1]-ys[i])/(xs[i+1]-xs[i]):0;
            m[i]=i==0?s1:i==n-1?s0:(s0*s1<=0?0:2*s0*s1/(s0+s1));
        }
        float bottom=y(baseline);
        for(int i=1;i<n;i++) {
            float left=x(xs[i-1]),right=x(xs[i]);
            if(right<=left) continue;
            for(int px=Math.max(state.l,(int)Math.floor(left));px<Math.min(state.r,(int)Math.ceil(right));px++) {
                float u=Math.max(0,Math.min(1,(px+.5f-left)/(right-left)));
                float yy=y(hermite(ys[i-1],ys[i],m[i-1]*(xs[i]-xs[i-1]),m[i]*(xs[i]-xs[i-1]),u));
                float depth=Math.max(1,bottom-yy);
                for(int py=Math.max(state.t,(int)Math.floor(yy));py<Math.min(state.b,(int)Math.ceil(bottom));py++) {
                    float f=1-Math.min(1,(py+.5f-yy)/depth);
                    pixel(px,py,(color&0xffffff)|0x58000000,Math.min(1,py+1-yy)*f*f);
                }
            }
            float px=xs[i-1],py=ys[i-1];
            for(int j=1;j<=12;j++) {
                float u=j/12f,nx=xs[i-1]+(xs[i]-xs[i-1])*u;
                float ny=hermite(ys[i-1],ys[i],m[i-1]*(xs[i]-xs[i-1]),m[i]*(xs[i]-xs[i-1]),u);
                line(px,py,nx,ny,lineWidth,color);px=nx;py=ny;
            }
        }
    }
    private static float hermite(float p0,float p1,float m0,float m1,float u) {
        float u2=u*u,u3=u2*u;
        return (2*u3-3*u2+1)*p0+(u3-2*u2+u)*m0+(-2*u3+3*u2)*p1+(u3-u2)*m1;
    }
    float textWidth(String text,float size,boolean bold) { return textWidth(text,size,bold,0); }
    float textWidth(String text,float size,boolean bold,float tracking) {
        FontAtlas font=bold?BOLD:REG;
        text=UiText.readable(text,font::supports);
        float width=0;
        for(int i=0;i<text.length();) {
            int cp=text.codePointAt(i);i+=Character.charCount(cp);
            width+=font.glyph(cp).advance*size/48+tracking;
        }
        return width;
    }
    void text(String text,float x,float y,float size,int color,boolean bold) { text(text,x,y,size,color,bold,0); }
    void text(String text,float x,float y,float size,int color,boolean bold,float tracking) {
        FontAtlas font=bold?BOLD:REG;
        text=UiText.readable(text,font::supports);
        float factor=size/48, pen=x, baseline=y+font.ascent*factor;
        for(int i=0;i<text.length();) {
            int cp=text.codePointAt(i);i+=Character.charCount(cp);
            Glyph glyph=font.glyph(cp);
            // Snap origins, but keep fractional advances so the measured line width stays correct.
            int originX=Math.round(x(pen)),originY=Math.round(y(baseline));
            float l=glyph.x*factor*state.sx,t=glyph.y*factor*state.sy;
            float sx=state.sx*factor,sy=state.sy*factor;
            int left=(int)Math.floor(l),top=(int)Math.floor(t);
            int right=(int)Math.ceil(l+glyph.w*sx),bottom=(int)Math.ceil(t+glyph.h*sy);
            int x0=Math.max(state.l,originX+left),x1=Math.min(state.r,originX+right);
            int y0=Math.max(state.t,originY+top),y1=Math.min(state.b,originY+bottom);
            if(x0<x1 && y0<y1 && sx>0 && sy>0) {
                GlyphKey key=new GlyphKey(glyph,factor,state.sx,state.sy);
                RasterGlyph raster=glyphCache.get(key);
                if(raster==null) {
                    raster=rasterize(glyph,l,t,sx,sy,left,top,right,bottom);
                    int bytes=raster.coverage.length*Float.BYTES;
                    if(bytes<=GLYPH_CACHE_LIMIT) {
                        while(glyphCacheBytes+bytes>GLYPH_CACHE_LIMIT && !glyphCache.isEmpty()) {
                            var oldest=glyphCache.pollFirstEntry();
                            glyphCacheBytes-=oldest.getValue().coverage.length*Float.BYTES;
                        }
                        glyphCache.put(key,raster);glyphCacheBytes+=bytes;
                    }
                }
                for(int py=y0;py<y1;py++) {
                    int at=(py-originY-top)*raster.width+x0-originX-left;
                    for(int px=x0;px<x1;px++) pixel(px,py,color,raster.coverage[at++]);
                }
            }
            pen+=glyph.advance*factor+tracking;
        }
    }
    private record GlyphKey(Glyph glyph,float factor,float sx,float sy) {}
    private record RasterGlyph(int width,float[] coverage) {}
    private static RasterGlyph rasterize(Glyph glyph,float l,float t,float sx,float sy,
                                         int x0,int y0,int x1,int y1) {
        float[] coverageMask=new float[(x1-x0)*(y1-y0)];
        int at=0;
        for(int py=y0;py<y1;py++) for(int px=x0;px<x1;px++) {
                if(sx<0.85f || sy<0.85f) {
                    float left=(px-l)/sx,right=(px+1-l)/sx,top=(py-t)/sy,bottom=(py+1-t)/sy;
                    float sum=0;
                    for(int gy=Math.max(0,(int)Math.floor(top));gy<Math.min(glyph.h,(int)Math.ceil(bottom));gy++)
                        for(int gx=Math.max(0,(int)Math.floor(left));gx<Math.min(glyph.w,(int)Math.ceil(right));gx++)
                            sum+=glyph.at(gx,gy)*(Math.min(right,gx+1)-Math.max(left,gx))
                                *(Math.min(bottom,gy+1)-Math.max(top,gy));
                    float coverage=sum/((right-left)*(bottom-top)*255);
                    coverageMask[at++]=coverage*(1.36f-.36f*coverage);
                    continue;
                }
                float gx=(px+.5f-l)/sx-.5f,gy=(py+.5f-t)/sy-.5f;
                int ix=(int)Math.floor(gx),iy=(int)Math.floor(gy);
                float fx=gx-ix,fy=gy-iy;
                float alpha=(glyph.at(ix,iy)*(1-fx)+glyph.at(ix+1,iy)*fx)*(1-fy)
                    +(glyph.at(ix,iy+1)*(1-fx)+glyph.at(ix+1,iy+1)*fx)*fy;
                coverageMask[at++]=alpha/255;
        }
        return new RasterGlyph(x1-x0,coverageMask);
    }
    private record Glyph(float advance,int x,int y,int w,int h,byte[] data) {
        int at(int x,int y) { return x<0||y<0||x>=w||y>=h?0:data[y*w+x]&255; }
    }
    private static final class FontAtlas {
        final Glyph[] glyphs=new Glyph[256];
        float ascent;
        boolean supports(int cp) {return cp>=0&&cp<glyphs.length&&glyphs[cp]!=null;}
        Glyph glyph(int cp) { return cp>=0 && cp<256 && glyphs[cp]!=null?glyphs[cp]:glyphs['?']; }
        static FontAtlas load(String name) {
            try(var in=new DataInputStream(new BufferedInputStream(
                SmoothCanvas.class.getResourceAsStream("/assets/uns/fonts/"+name+".glyphs")))) {
                if(in.readInt()!=0x554e5346) throw new IOException("Invalid font atlas");
                FontAtlas font=new FontAtlas();font.ascent=in.readFloat();
                int count=in.readInt();
                for(int i=0;i<count;i++) {
                    int cp=in.readInt();float advance=in.readFloat();
                    int x=in.readInt(),y=in.readInt(),w=in.readInt(),h=in.readInt();
                    byte[] data=new byte[w*h];in.readFully(data);
                    font.glyphs[cp]=new Glyph(advance,x,y,w,h,data);
                }
                return font;
            } catch(Exception ex) { throw new ExceptionInInitializerError(ex); }
        }
    }
}
