package dev.uns.client;

import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector4f;

/** Theme-aware detector HUD plus depth-independent chest outlines and guidance. */
final class MetalDetectorOverlay {
    static final int WIDTH=248,HEIGHT=70,HUD_SLOT=28;
    record Point(float x,float y){}
    static HudLayout.Bounds bounds(int width,int height){return HudLayout.bounds(HUD_SLOT,width,height,WIDTH,HEIGHT);}
    static void preview(GuiGraphicsExtractor g,HudLayout.Bounds bounds){
        HudStyle.use(36);Ui.theme(UnsClient.STATS.option("uiTheme",Ui.DEFAULT_THEME,Ui.THEMES.length));
        status(g,bounds,"Treasure located!","18m away - follow the tracer",VisualFeatures.color(UnsClient.STATS.option("metalDetectorColor",7,VisualFeatures.PALETTE.length)),true);
    }
    static void status(GuiGraphicsExtractor g,HudLayout.Bounds bounds,String message,String detail,int accent,boolean found){
        var pose=g.pose();pose.pushMatrix();pose.translate(bounds.x(),bounds.y());pose.scale(bounds.width()/(float)WIDTH,bounds.height()/(float)HEIGHT);
        try{
            HudStyle.graphicsFrame(g,0,0,WIDTH,HEIGHT);
            int title=HudStyle.design()==1?0xff444444:accent;
            g.fill(8,23,WIDTH-8,24,(accent&0xffffff)|0x66000000);
            var font=Minecraft.getInstance().font;
            HudFont.draw(g,font,HudFont.bold("METAL DETECTOR"),10,9,title,false);
            HudFont.draw(g,font,HudFont.fit(message,WIDTH-20),10,32,found?accent:HudStyle.LABEL,false);
            HudFont.draw(g,font,HudFont.fit(detail,WIDTH-20),10,50,HudStyle.MUTED,false);
        }finally{pose.popMatrix();}
    }
    static void markers(GuiGraphicsExtractor g,List<BlockPos> chests,int accent,boolean found){
        var client=Minecraft.getInstance();var camera=client.gameRenderer.mainCamera();
        Vec3 eye=camera.position();var projection=camera.getViewRotationProjectionMatrix(new Matrix4f());
        boolean outlines=UnsClient.STATS.flag("metalDetectorOutlines",true),tracers=UnsClient.STATS.flag("metalDetectorTracers",true);
        int tint=found?accent:Ui.mix(accent,0xffb0b5c4,.55f);
        for(BlockPos chest:chests){
            if(outlines)box(g,eye,projection,chest,tint);
            if(tracers&&(found||UnsClient.STATS.flag("metalDetectorPossibleTracers",false))){
                Point end=tracerEnd(g.guiWidth(),g.guiHeight(),clip(eye,projection,Vec3.atCenterOf(chest)));
                if(end!=null)line(g,new Point(g.guiWidth()/2f,g.guiHeight()/2f),end,(tint&0xffffff)|0xb0000000,1);
            }
            Point label=project(g,eye,projection,new Vec3(chest.getX()+.5,chest.getY()+1.2,chest.getZ()+.5));
            if(label==null)continue;
            String name=found?"Treasure":"Possible treasure";
            if(UnsClient.STATS.flag("metalDetectorDistance",true))name+="  "+Math.round(client.player.position().distanceTo(Vec3.atCenterOf(chest)))+"m";
            var text=HudFont.text(name);int width=client.font.width(text)+12;
            int x=Math.clamp(Math.round(label.x)-width/2,2,Math.max(2,g.guiWidth()-width-2)),y=Math.round(label.y)-18;
            HudStyle.graphicsFrame(g,x,y,width,16);
            HudFont.draw(g,client.font,text,x+6,y+4,HudStyle.design()==1?0xff303030:tint,false);
        }
    }
    private static Vector4f clip(Vec3 eye,Matrix4f projection,Vec3 position){return new Vector4f((float)(position.x-eye.x),(float)(position.y-eye.y),(float)(position.z-eye.z),1).mul(projection);}
    private static Point project(GuiGraphicsExtractor g,Vec3 eye,Matrix4f projection,Vec3 position){
        var clip=clip(eye,projection,position);
        if(clip.w<=.03f)return null;float x=clip.x/clip.w,y=clip.y/clip.w;
        if(!Float.isFinite(x)||!Float.isFinite(y)||Math.abs(x)>1.2f||Math.abs(y)>1.2f)return null;
        return new Point((x+1)*g.guiWidth()/2,(1-y)*g.guiHeight()/2);
    }
    /** Clamp guidance to the viewport even when the target is offscreen/behind. */
    static Point tracerEnd(int width,int height,Vector4f clip){
        if(!Float.isFinite(clip.x)||!Float.isFinite(clip.y)||!Float.isFinite(clip.w))return null;
        float cx=width/2f,cy=height/2f,divisor=Math.max(.001f,Math.abs(clip.w));
        float dx=clip.x/divisor*cx,dy=-clip.y/divisor*cy;
        if(clip.w<=.03f&&Math.abs(dx)+Math.abs(dy)<.001f)dy=cy;
        float fit=Math.max(Math.abs(dx)/Math.max(1,cx-5),Math.abs(dy)/Math.max(1,cy-5));
        if(fit>1||clip.w<=.03f&&fit>0){dx/=fit;dy/=fit;}
        return new Point(cx+dx,cy+dy);
    }
    private static void box(GuiGraphicsExtractor g,Vec3 eye,Matrix4f projection,BlockPos chest,int tint){
        Point[] corners=new Point[8];
        for(int i=0;i<8;i++)corners[i]=project(g,eye,projection,new Vec3(chest.getX()+((i&1)==0?.025:.975),chest.getY()+((i&2)==0?.025:.975),chest.getZ()+((i&4)==0?.025:.975)));
        for(int i=0;i<8;i++)for(int bit:new int[]{1,2,4})if((i&bit)==0&&corners[i]!=null&&corners[i|bit]!=null){
            line(g,corners[i],corners[i|bit],0x99000000,3);line(g,corners[i],corners[i|bit],(tint&0xffffff)|0xf0000000,1);
        }
    }
    private static void line(GuiGraphicsExtractor g,Point a,Point b,int tint,int thickness){
        float dx=b.x-a.x,dy=b.y-a.y,length=(float)Math.hypot(dx,dy);if(length<.1f||length>2*Math.max(g.guiWidth(),g.guiHeight()))return;
        var pose=g.pose();pose.pushMatrix();pose.translate(a.x,a.y);pose.rotate((float)Math.atan2(dy,dx));
        try{g.fill(0,-thickness/2,Math.max(1,Math.round(length)),(thickness+1)/2,tint);}finally{pose.popMatrix();}
    }
    private MetalDetectorOverlay(){}
}
