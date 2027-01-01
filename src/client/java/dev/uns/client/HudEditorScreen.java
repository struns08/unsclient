package dev.uns.client;

import dev.uns.client.dungeon.DungeonHud;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import java.util.Arrays;

/** Drag previews in the same GUI coordinate space used by the live HUD. */
final class HudEditorScreen extends Screen {
    private static final float BAR_W=860,BAR_H=76;
    private static final String[] NAMES={"Commissions","Powder","Minimap","Health bar","Mana bar","Ability cooldowns","Notification cards","Slayer HUD","Slayer boss health","Sack Value","Drill fuel","Fishing timer","Pet Display","Custom Profit Tracker","Quick Fish","Crafting Helper","Event notifications","Forge Timer","Vitality bar","Speed bar","Defence bar","","Diana Profit Tracker","Mythological Creature Tracker","Dungeon Run","Dungeon Map","Goldor Terminals","Dungeon Info","Metal Detector","Fresh Tools","Kuudra Health","Foraging Session Tracker","Slayer Session Summary","Vanquisher Tracker","Item Collection Log"};
    static int slotCount() {return NAMES.length;}
    private static final int SACK=9;
    private static final String[] TABS={"Game HUD","Inventory HUD"};
    private boolean editingSack;
    private final UnsScreen previous;
    private final DashboardTexture chrome=new DashboardTexture("hud_editor_controls");
    private final SmoothCanvas canvas=new SmoothCanvas();
    private final Ui ui=new Ui(canvas);
    private final HudLayout.Bounds[] bounds=new HudLayout.Bounds[NAMES.length];
    private int dragging=-1,hovered=-1,selected=-1;
    private double grabX,grabY,startMouseX,startMouseY;
    private float startScale;
    private HudLayout.Bounds startBounds;
    private boolean resizing;
    private float barScale=1;
    private int barX,barY;
    private int guideX=-1,guideY=-1;
    private long lastFrame=System.nanoTime();

    HudEditorScreen(UnsScreen previous) { super(Component.literal("HUD layout"));this.previous=previous; }
    @Override public boolean isPauseScreen() { return false; }
    @Override public void extractBackground(GuiGraphicsExtractor g,int mouseX,int mouseY,float delta) {}

    private static int handleSize(int i) { return i>=3?6:12; }
    private HudLayout.Bounds boundsFor(int i) {
        if(i==34) return ItemCollectionLog.bounds(width,height);
        if(i==33) return VanquisherTracker.bounds(width,height);
        if(i==32) return SlayerSessionSummary.bounds(width,height);
        if(i==31) return ForagingTracker.bounds(width,height);
        if(i==29 || i==30) return KuudraTools.bounds(i,width,height);
        if(i==28) return MetalDetectorOverlay.bounds(width,height);
        if(i>=24) return DungeonHud.previewBounds(i,width,height);
        if(i>=22) return DianaTracker.bounds(i,width,height);
        if(i==17) return ForgeTimerHud.bounds(width,height);
        if(i==16) return NotificationHud.eventBounds(width,height);
        if(i==5) return HudLayout.bounds(i,width,height,AbilityCooldownHud.WIDTH,AbilityCooldownHud.previewHeight());
        if(i==6) return HudLayout.bounds(i,width,height,DropAlerts.previewWidth(),DropAlerts.previewHeight());
        if(i==7) return Slayers.hudBounds(width,height);
        if(i==8) return Slayers.bossHealthBounds(width,height);
        if(i==SACK) return SackValueHud.previewBounds(width,height);
        if(i==10) return NotificationHud.fuelBounds(width,height);
        if(i==11) return FishingTimer.bounds(width,height);
        if(i==12) return PetDisplay.bounds(width,height);
        if(i==13) return ProfitTracker.bounds(width,height);
        if(i==14) return QuickFish.bounds(width,height);
        if(i==15) return CraftHelper.bounds(width,height);
        if(i>=3) return VisualFeatures.status(i).bounds(width,height);
        var panel=MiningFeatures.previewPanel(i);
        return HudLayout.bounds(i,width,height,panel.width(),panel.height());
    }

    @Override public void extractRenderState(GuiGraphicsExtractor g,int mouseX,int mouseY,float delta) {
        if(width<=0 || height<=0) return;
        Ui.theme(UnsClient.STATS.option("uiTheme",Ui.DEFAULT_THEME,Ui.THEMES.length));
        int accent=Ui.ACCENT;
        g.fill(0,0,width,height,0xcc000000);
        // Safe area and center guides.
        int safe=0x33000000|(accent&0xffffff);
        g.fill(8,8,width-8,9,safe);
        g.fill(8,height-9,width-8,height-8,safe);
        g.fill(8,8,9,height-8,safe);
        g.fill(width-9,8,width-8,height-8,safe);
        g.fill(width/2,8,width/2+1,height-8,0x14ffffff);
        g.fill(8,height/2,width-8,height/2+1,0x14ffffff);

        hovered=-1;
        for(int i=NAMES.length-1;i>=0;i--) {
            if(editingSack!=(i==SACK || i==15) || !enabled(i)) {bounds[i]=null;continue;}
            bounds[i]=boundsFor(i);
            if(hovered<0 && bounds[i].contains(mouseX,mouseY)) hovered=i;
        }
        if(dragging>=0) hovered=dragging;
        for(int i=0;i<NAMES.length;i++) {
            var b=bounds[i];
            if(b==null) continue;
            boolean active=hovered==i,pick=selected==i;
            if(i==5) AbilityCooldownHud.renderPreview(g,b);
            else if(i==34) ItemCollectionLog.renderPreview(g,b);
            else if(i==33) VanquisherTracker.renderPreview(g,b);
            else if(i==32) SlayerSessionSummary.preview(g,b);
            else if(i==31) ForagingTracker.renderPreview(g,b);
            else if(i==6) DropAlerts.renderPreview(g,b);
            else if(i==7) Slayers.renderPreview(g,b);
            else if(i==8) Slayers.renderBossPreview(g,b);
            else if(i==9) SackValueHud.renderPreview(g,b);
            else if(i==10) NotificationHud.renderFuelPreview(g,b);
            else if(i==11) FishingTimer.renderPreview(g,b);
            else if(i==12) PetDisplay.renderPreview(g,b);
            else if(i==13) ProfitTracker.renderPreview(g,b);
            else if(i==14) QuickFish.renderPreview(g,b);
            else if(i==15) CraftHelper.renderPreview(g,b);
            else if(i==16) NotificationHud.renderEventPreview(g,b);
            else if(i==17) ForgeTimerHud.renderPreview(g,b);
            else if(i==28) MetalDetectorOverlay.preview(g,b);
            else if(i==29 || i==30) KuudraTools.preview(g,b,i);
            else if(i>=24) DungeonHud.preview(g,b,i);
            else if(i>=22) DianaTracker.draw(g,b,i,true);
            else if(i>=3) VisualFeatures.drawStatus(g,b,VisualFeatures.status(i),true);
            else MiningFeatures.previewPanel(i).drawAt(g,b);
            int line=active?0xff000000|(accent&0xffffff):pick?0xaa000000|(accent&0xffffff):0x44ffffff;
            int t=active?2:1;
            g.fill(b.x()-t-1,b.y()-t-1,b.x()+b.width()+t+1,b.y()-1,line);
            g.fill(b.x()-t-1,b.y()+b.height()+1,b.x()+b.width()+t+1,b.y()+b.height()+t+1,line);
            g.fill(b.x()-t-1,b.y()-1,b.x()-1,b.y()+b.height()+1,line);
            g.fill(b.x()+b.width()+1,b.y()-1,b.x()+b.width()+t+1,b.y()+b.height()+1,line);
            int hs=handleSize(i);
            g.fill(b.x()+b.width()-hs,b.y()+b.height()-hs,b.x()+b.width(),b.y()+b.height(),active?0xffffffff:0xff000000|(accent&0xffffff));
            if(active || pick) {
                String name=NAMES[i]+(i==10?"  "+Math.round(100*UnsClient.STATS.hudScale(i))+"%":"");
                int cw=font.width(name)+10,cy=b.y()>16?b.y()-15:b.y()+b.height()+4;
                g.fill(b.x(),cy,b.x()+cw,cy+12,0xee0b0e1f);
                g.fill(b.x(),cy,b.x()+2,cy+12,0xff000000|(accent&0xffffff));
                g.text(font,name,b.x()+5,cy+2,0xffeef0ff,false);
            }
        }
        if(guideX>=0) g.fill(guideX,0,guideX+1,height,Ui.alpha(Ui.ACCENT2,.73f));
        if(guideY>=0) g.fill(0,guideY,width,guideY+1,Ui.alpha(Ui.ACCENT2,.73f));
        drawToolbar(g,mouseX,mouseY);
    }

    private void selectTab(int tab) {
        editingSack=tab==1;
        dragging=hovered=selected=guideX=guideY=-1;
        resizing=false;
        Arrays.fill(bounds,null);
    }

    private boolean enabled(int index) {
        var stats=UnsClient.STATS;
        return switch(index) {
            case 0 -> stats.extra(3);
            case 1 -> stats.extra(4);
            case 2 -> stats.extra(5);
            case 3,4,18,19,20 -> stats.flag("bars",false);
            case 5 -> stats.flag("abilityCooldownHud",false);
            case 6 -> stats.flag("dropAlerts",false) && stats.flag("dropCard",true);
            case 7 -> stats.flag("slayer",false) && stats.flag("slayer.hud",true);
            case 8 -> stats.flag("slayer",false) && stats.flag("slayer.bossBar",true);
            case 9 -> stats.flag("sackValue",true);
            case 10 -> stats.flag("fuelNotifications",false);
            case 11 -> stats.flag("fishingTimer",false);
            case 12 -> stats.flag("petDisplay",false);
            case 13 -> stats.flag("profitTracker",false);
            case 14 -> stats.flag("quickFish",false) && QuickFish.hudStyle()!=2;
            case 15 -> CraftHelper.enabled();
            case 16 -> stats.flag("eventAlerts",false);
            case 17 -> stats.flag("forgeTimerHud",false);
            case 22,23 -> DianaTracker.enabled(index);
            case 24,25,26,27 -> DungeonHud.enabled(index);
            case 28 -> stats.flag("metalDetectorSolver",false) && stats.flag("metalDetectorHud",true);
            case 29,30 -> KuudraTools.hudEnabled(index);
            case 31 -> ForagingTracker.enabled();
            case 32 -> SlayerSessionSummary.enabled();
            case 33 -> VanquisherTracker.enabled();
            case 34 -> ItemCollectionLog.enabled();
            default -> false;
        };
    }

    private void drawToolbar(GuiGraphicsExtractor g,int mouseX,int mouseY) {
        float barW=Math.min(Math.max(540,920f/minecraft.getWindow().getGuiScale()),width-16);
        barScale=barW/BAR_W;
        float barH=BAR_H*barScale;
        barX=Math.round((width-barW)/2);barY=Math.max(6,Math.round(10*Math.min(1,barScale*1.4f)));
        int gs=Math.max(1,minecraft.getWindow().getGuiScale());
        int tw=Math.max(1,Math.round(barW)*gs),th=Math.max(1,Math.round(barH)*gs);
        chrome.resize(tw,th);
        long now=System.nanoTime();
        float dt=Math.min(.05f,Math.max(.016f,(now-lastFrame)/1e9f));lastFrame=now;
        canvas.begin(chrome.pixels(),tw,th,tw/BAR_W);
        ui.begin(dt,UnsClient.STATS.flag("uiAnimations",true));
        ui.mx=(mouseX-barX)/barScale;ui.my=(mouseY-barY)/barScale;
        canvas.shadow(0,0,BAR_W,BAR_H,16,6,30);
        canvas.round(0,0,BAR_W,BAR_H,16,Ui.PANEL);
        canvas.stroke(0,0,BAR_W,BAR_H,16,1.2f,Ui.BORDER_HI);
        ui.iconTile(18,18,40,editingSack?"cube":"hud",Ui.ACCENT,true);
        boolean snap=UnsClient.STATS.flag("hudSnap",true);
        float right=BAR_W-18,doneW=96,resetW=84,snapW=108;
        float snapX=right-doneW-8-resetW-8-snapW;
        ui.segmented("editorTabs",72,18,40,TABS,editingSack?1:0,108,this::selectTab);
        ui.text("Drag to move",316,18,14,Ui.TEXT,true);
        ui.text("Pull corner to resize",316,39,12.5f,Ui.MUTED,false);
        float hv=ui.hover("snap",snapX,20,snapW,36);
        canvas.round(snapX,20,snapW,36,10,Ui.mix(Ui.FIELD,Ui.CARD_HI,hv));
        canvas.stroke(snapX,20,snapW,36,10,1,Ui.mix(Ui.BORDER,Ui.BORDER_HI,hv));
        ui.text("Snap",snapX+14,20+(36-14*Ui.LH)/2,14,Ui.TEXT,true);
        ui.switchVisual("snap",snapX+snapW-14-40,27,snap);
        ui.hit(snapX,20,snapW,36,()->{UnsClient.STATS.setFlag("hudSnap",!snap);UnsClient.STATS.save();});
        ui.button("reset",right-doneW-8-resetW,20,resetW,36,"Reset",Ui.Kind.SECONDARY,false,
            ()->{
                for(int i=0;i<NAMES.length;i++)
                    if(editingSack==(i==SACK || i==15) && enabled(i)) UnsClient.STATS.resetHudPositions(i,i+1);
                UnsClient.STATS.save();
            });
        ui.button("done",right-doneW,20,doneW,36,"Done",Ui.Kind.PRIMARY,false,this::onClose);
        canvas.end();
        chrome.upload();
        chrome.draw(g,barX,barY,Math.round(barW),Math.round(barH));
    }

    @Override public boolean mouseClicked(MouseButtonEvent event,boolean doubleClick) {
        if(event.button()!=InputConstants.MOUSE_BUTTON_LEFT) return false;
        double x=event.x(),y=event.y();
        double bx=(x-barX)/barScale,by=(y-barY)/barScale;
        if(bx>=0 && bx<BAR_W && by>=0 && by<BAR_H) {
            ui.mx=bx;ui.my=by;
            for(int i=ui.hits.size()-1;i>=0;i--) {
                Ui.Hit hit=ui.hits.get(i);
                if(hit.contains(bx,by)) {hit.action().run();break;}
            }
            return true;
        }
        for(int i=NAMES.length-1;i>=0;i--) if(bounds[i]!=null && bounds[i].contains(x,y)) {
            dragging=i;selected=i;startBounds=bounds[i];grabX=x-startBounds.x();grabY=y-startBounds.y();
            int handle=handleSize(i)+2;
            resizing=grabX>=startBounds.width()-handle && grabY>=startBounds.height()-handle;
            startMouseX=x;startMouseY=y;startScale=UnsClient.STATS.hudScale(i);
            return true;
        }
        selected=-1;
        return true;
    }
    @Override public boolean mouseDragged(MouseButtonEvent event,double dx,double dy) {
        if(dragging>=0 && bounds[dragging]!=null) {
            if(resizing) {
                double w=startBounds.width(),h=startBounds.height();
                double change=((event.x()-startMouseX)*w+(event.y()-startMouseY)*h)/(w*w+h*h);
                UnsClient.STATS.setHudScale(dragging,startScale*(float)(1+change));
                var resized=boundsFor(dragging);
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
                    for(int i=0;i<NAMES.length;i++) if(i!=dragging && bounds[i]!=null) {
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
        chrome.close();MiningFeatures.closePreviews();AbilityCooldownHud.closePreview();DropAlerts.closePreview();
        ForgeTimerHud.closePreview();
        super.removed();
    }
}
