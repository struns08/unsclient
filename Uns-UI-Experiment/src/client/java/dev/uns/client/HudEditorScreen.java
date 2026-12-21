package dev.uns.client;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/** Drag previews in the same GUI coordinate space used by the live HUD. */
final class HudEditorScreen extends Screen {
    private final UnsScreen previous;
    private final DashboardTexture chrome=new DashboardTexture("hud_editor_controls");
    private final SmoothCanvas canvas=new SmoothCanvas();
    private final HudLayout.Bounds[] bounds=new HudLayout.Bounds[5];
    private int dragging=-1;
    private double grabX,grabY,startMouseX,startMouseY;
    private float startScale;
    private HudLayout.Bounds startBounds;
    private boolean resizing;
    private float barScale;
    private int barX,barY;
    private boolean chromeReady;
    private int guideX=-1,guideY=-1;

    HudEditorScreen(UnsScreen previous) { super(Component.literal("HUD layout"));this.previous=previous; }
    @Override public boolean isPauseScreen() { return false; }
    @Override public void extractBackground(GuiGraphicsExtractor g,int mouseX,int mouseY,float delta) {}
    @Override public void extractRenderState(GuiGraphicsExtractor g,int mouseX,int mouseY,float delta) {
        if(width<=0 || height<=0) return;
        g.fill(0,0,width,height,0x77101426);
        for(int i=0;i<5;i++) {
            if(i>=3) {
                var b=HudLayout.bounds(i,width,height,91,15);
                bounds[i]=b;
                if(b.contains(mouseX,mouseY) || dragging==i)
                    g.fill(b.x()-2,b.y()-2,b.x()+b.width()+2,b.y()+b.height()+2,0xffa997ff);
                VisualFeatures.drawStatus(g,b,i,true);
                g.fill(b.x()+b.width()-5,b.y()+b.height()-5,b.x()+b.width(),b.y()+b.height(),0xffa997ff);
                continue;
            }
            var panel=MiningFeatures.previewPanel(i);
            var b=HudLayout.bounds(i,width,height,panel.width(),panel.height());
            bounds[i]=b;
            boolean hover=b.contains(mouseX,mouseY) || dragging==i;
            if(hover) g.fill(b.x()-2,b.y()-2,b.x()+b.width()+2,b.y()+b.height()+2,0xffa997ff);
            panel.drawAt(g,b);
            g.fill(b.x()+b.width()-10,b.y()+b.height()-10,b.x()+b.width(),b.y()+b.height(),0xffa997ff);
        }
        if(guideX>=0) g.fill(guideX,0,guideX+1,height,0xbb53cbb7);
        if(guideY>=0) g.fill(0,guideY,width,guideY+1,0xbb53cbb7);
        if(!chromeReady) {
            chrome.resize(1200,144);
            canvas.begin(chrome.pixels(),1200,144,2);
            canvas.round(0,0,600,72,12,0xff353b55);
            canvas.round(1,1,598,70,11,0xff181c2e);
            canvas.text("HUD layout",14,10,18,0xffeef0ff,true);
            canvas.text("Drag panels to move them.",14,35,12,0xffaeb5d2,false);
            canvas.text("Drag corners to resize. Snap aligns panels.",14,50,11,0xff767f9f,false);
            canvas.round(300,19,102,34,8,0xff353b55);
            canvas.text("Reset",324,27,14,0xffeef0ff,true);
            canvas.round(500,19,86,34,8,0xffa997ff);
            canvas.text("Done",523,27,14,0xff181c2e,true);
            canvas.end();chrome.upload();chromeReady=true;
        }
        barScale=Math.min(1,Math.max(.1f,(width-16)/600f));
        int w=Math.round(600*barScale),h=Math.round(72*barScale);
        barX=(width-w)/2;barY=Math.max(4,(int)(8*barScale));
        chrome.draw(g,barX,barY,w,h);
        int sx=barX+Math.round(410*barScale),sy=barY+Math.round(19*barScale);
        g.fill(sx,sy,sx+Math.round(82*barScale),sy+Math.round(34*barScale),
            UnsClient.STATS.flag("hudSnap",true)?0xff6256a0:0xff353b55);
        g.text(font,"Snap "+(UnsClient.STATS.flag("hudSnap",true)?"ON":"OFF"),sx+Math.round(5*barScale),
            sy+Math.round(11*barScale),0xffeef0ff,false);
    }
    @Override public boolean mouseClicked(MouseButtonEvent event,boolean doubleClick) {
        if(event.button()!=InputConstants.MOUSE_BUTTON_LEFT) return false;
        double x=event.x(),y=event.y();
        double bx=(x-barX)/barScale,by=(y-barY)/barScale;
        if(by>=19 && by<53 && bx>=300 && bx<586) {
            if(bx<402) { UnsClient.STATS.resetHudPositions();UnsClient.STATS.save(); }
            else if(bx>=410 && bx<492) {UnsClient.STATS.setFlag("hudSnap",!UnsClient.STATS.flag("hudSnap",true));UnsClient.STATS.save();}
            else if(bx>=500) onClose();
            return true;
        }
        for(int i=4;i>=0;i--) if(bounds[i]!=null && bounds[i].contains(x,y)) {
            dragging=i;startBounds=bounds[i];grabX=x-startBounds.x();grabY=y-startBounds.y();
            int handle=i>=3?5:14;
            resizing=grabX>=startBounds.width()-handle && grabY>=startBounds.height()-handle;
            startMouseX=x;startMouseY=y;startScale=UnsClient.STATS.hudScale(i);
            return true;
        }
        return true;
    }
    @Override public boolean mouseDragged(MouseButtonEvent event,double dx,double dy) {
        if(dragging>=0 && bounds[dragging]!=null) {
            if(resizing) {
                double w=startBounds.width(),h=startBounds.height();
                double change=((event.x()-startMouseX)*w+(event.y()-startMouseY)*h)/(w*w+h*h);
                UnsClient.STATS.setHudScale(dragging,startScale*(float)(1+change));
                var resized=dragging>=3?HudLayout.bounds(dragging,width,height,91,15):
                    HudLayout.bounds(dragging,width,height,MiningFeatures.previewPanel(dragging).width(),MiningFeatures.previewPanel(dragging).height());
                HudLayout.move(dragging,resized,width,height,startBounds.x(),startBounds.y());
            } else {
                double x=event.x()-grabX,y=event.y()-grabY;
                var b=bounds[dragging];guideX=guideY=-1;
                if(UnsClient.STATS.flag("hudSnap",true)) {
                    double[] xs={8,(width-b.width())/2.0,width-b.width()-8};
                    double[] ys={8,(height-b.height())/2.0,height-b.height()-8};
                    double bestX=7,bestY=7;
                    for(double target:xs) if(Math.abs(x-target)<bestX) {bestX=Math.abs(x-target);guideX=(int)Math.round(target);x=target;}
                    for(double target:ys) if(Math.abs(y-target)<bestY) {bestY=Math.abs(y-target);guideY=(int)Math.round(target);y=target;}
                    for(int i=0;i<5;i++) if(i!=dragging && bounds[i]!=null) {
                        var other=bounds[i];
                        for(double target:new double[]{other.x(),other.x()+other.width()-b.width()})
                            if(Math.abs(x-target)<bestX) {bestX=Math.abs(x-target);x=target;guideX=(int)target;}
                        for(double target:new double[]{other.y(),other.y()+other.height()-b.height()})
                            if(Math.abs(y-target)<bestY) {bestY=Math.abs(y-target);y=target;guideY=(int)target;}
                    }
                }
                HudLayout.move(dragging,b,width,height,x,y);
            }
            return true;
        }
        return false;
    }
    @Override public boolean mouseReleased(MouseButtonEvent event) {
        if(dragging>=0) {dragging=-1;resizing=false;guideX=guideY=-1;UnsClient.STATS.save();return true;}
        return false;
    }
    @Override public void onClose() { minecraft.gui.setScreen(previous); }
    @Override public void removed() {
        if(dragging>=0) UnsClient.STATS.save();
        chrome.close();chromeReady=false;MiningFeatures.closePreviews();super.removed();
    }
}



