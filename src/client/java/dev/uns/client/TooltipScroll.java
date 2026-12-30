package dev.uns.client;

import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTextTooltip;
import dev.uns.client.mixin.ClientTextTooltipAccessor;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipPositioner;
import net.minecraft.client.gui.screens.inventory.tooltip.TooltipRenderUtil;
import net.minecraft.resources.Identifier;

/** Scroll state for any overflowing tooltip on the current screen. */
public final class TooltipScroll {
    static final int MODULE=99;
    static boolean enabled() {return UnsClient.STATS.flag("tooltipScrolling",true);}
    static float moved(float current,double amount,int maximum,int step) {return (float)Math.clamp(current-amount*step,0,maximum);}
    private static Screen screen;
    private static int fingerprint;
    private static float offset;
    private static int maximum;
    private static boolean active;
    private TooltipScroll() {}
    public static void beginFrame(Screen current) {
        if(screen!=current || !active) {offset=0;fingerprint=0;}
        screen=current;active=false;maximum=0;
    }
    public static boolean scroll(Screen current,double amount) {
        if(!enabled() || !active || screen!=current || amount==0 || maximum<=0) return false;
        offset=moved(offset,amount,maximum,12+UnsClient.STATS.option("tooltipScrollStep",12,49));
        return true;
    }
    public static boolean render(GuiGraphicsExtractor g,Font font,List<ClientTooltipComponent> lines,
            int mouseX,int mouseY,ClientTooltipPositioner positioner,Identifier style,boolean extra) {
        if(!enabled() || screen==null || Minecraft.getInstance().gui.screen()!=screen) {offset=0;active=false;return false;}
        Ui.theme(UnsClient.STATS.option("uiTheme",Ui.DEFAULT_THEME,Ui.THEMES.length));
        int w=0,h=extra && lines.size()!=1?0:-2;
        int[] hash={1};
        for(var line:lines) {
            w=Math.max(w,line.getWidth(font));h+=line.getHeight(font);
            hash[0]=31*hash[0]+line.getClass().hashCode();
            hash[0]=31*hash[0]+line.getWidth(font);
            if(line instanceof ClientTextTooltip text) {
                ((ClientTextTooltipAccessor)(Object)text).uns$text().accept((index,charStyle,codePoint)->{
                    hash[0]=31*hash[0]+codePoint;return true;
                });
            }
        }
        if(hash[0]!=fingerprint) {offset=0;fingerprint=hash[0];}
        int viewport=g.guiHeight()-20;
        if(viewport<20 || h<=viewport) {offset=0;active=false;maximum=0;return false;}
        active=true;maximum=h-viewport;offset=Math.max(0,Math.min(maximum,offset));
        var position=positioner.positionTooltip(g.guiWidth(),g.guiHeight(),mouseX,mouseY,w,viewport);
        int x=Math.max(6,Math.min(g.guiWidth()-w-6,position.x()));
        int y=10-Math.round(offset);
        // Move the entire native tooltip, including its border, rather than
        // clipping its contents into a newly invented scrolling panel.
        TooltipRenderUtil.extractTooltipBackground(g,x,y,w,h,style);
        g.enableScissor(0,0,g.guiWidth(),g.guiHeight());
        try {
            int top=y,localY=top;
            for(int i=0;i<lines.size();i++) {
                var line=lines.get(i);line.extractText(g,font,x,localY);
                localY+=line.getHeight(font)+(extra && i==0?2:0);
            }
            localY=top;
            for(int i=0;i<lines.size();i++) {
                var line=lines.get(i);line.extractImage(font,x,localY,w,h,g);
                localY+=line.getHeight(font)+(extra && i==0?2:0);
            }
        } finally {g.disableScissor();}
        return true;
    }
}
