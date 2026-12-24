package dev.uns.client;

import java.util.Locale;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/** A movable timer for the current fishing cast. */
final class FishingTimer {
    private static final int WIDTH=142,HEIGHT=46;
    private static final DashboardTexture TEXTURE=new DashboardTexture("fishing_timer");
    private static final SmoothCanvas CANVAS=new SmoothCanvas();
    private static int textureColor;
    private FishingTimer() {}

    static HudLayout.Bounds bounds(int width,int height) {return HudLayout.bounds(11,width,height,WIDTH,HEIGHT);}
    static void render(GuiGraphicsExtractor g,DeltaTracker delta) {
        var client=Minecraft.getInstance();
        if(!UnsClient.STATS.flag("fishingTimer",false) || client.player==null || client.player.fishing==null
                || client.gui.screen()!=null || !SkyblockContext.onSkyblock(client)) return;
        draw(g,bounds(g.guiWidth(),g.guiHeight()),client.player.fishing.tickCount/20.0);
    }
    static void renderPreview(GuiGraphicsExtractor g,HudLayout.Bounds bounds) {draw(g,bounds,12.4);}
    private static void draw(GuiGraphicsExtractor g,HudLayout.Bounds bounds,double seconds) {
        HudStyle.use(39);
        Ui.theme(UnsClient.STATS.option("uiTheme",Ui.DEFAULT_THEME,Ui.THEMES.length));
        int accent=Ui.ACCENT;
        boolean textOnly=UnsClient.STATS.flag("fishingTimerTextOnly",false);
        if(!textOnly) {
            if(HudStyle.token(accent)!=textureColor) {
                TEXTURE.resize(WIDTH*2,HEIGHT*2);
                CANVAS.begin(TEXTURE.pixels(),WIDTH*2,HEIGHT*2,2);
                HudStyle.panel(CANVAS,WIDTH,HEIGHT,accent,"clock");
                CANVAS.end();TEXTURE.upload();textureColor=HudStyle.token(accent);
            }
            TEXTURE.draw(g,bounds.x(),bounds.y(),bounds.width(),bounds.height());
        }
        var pose=g.pose();pose.pushMatrix();pose.translate(bounds.x(),bounds.y());
        pose.scale(bounds.width()/(float)WIDTH,bounds.height()/(float)HEIGHT);
        var font=Minecraft.getInstance().font;
        if(textOnly) {
            HudFont.draw(g,font,HudFont.bold("FISHING"),2,15,accent,false);
            HudFont.draw(g,font,HudFont.text(String.format(Locale.US,"%.1fs",seconds)),58,15,Ui.TEXT,false);
        } else {
            HudFont.draw(g,font,HudFont.bold("FISHING TIMER"),HudStyle.TITLE_X,9,accent,false);
            HudFont.draw(g,font,HudFont.text(String.format(Locale.US,"%.1f seconds",seconds)),10,30,HudStyle.LABEL,false);
        }
        pose.popMatrix();
    }
}
