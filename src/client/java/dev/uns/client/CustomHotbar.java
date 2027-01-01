package dev.uns.client;

import com.mojang.renderpearl.api.textures.FilterMode;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

/** Replaces hotbar artwork only; vanilla retains item rendering and input. */
public final class CustomHotbar {
    private static final Art BAR=new Art("hotbar_background",186,22);
    private static final Art SLOT=new Art("hotbar_selection",22,22);
    private static final Art OFFHAND=new Art("hotbar_offhand",29,24);
    private static Object world;
    private static float from,target;
    private static long changed;
    public static boolean enabled() {return UnsClient.STATS.flag("customHotbar",false);}
    public static float iconScale() {return UnsClient.STATS.option("customHotbarIconSize",0,2)==1 ? 1f : 14f/16f;}
    public static boolean sprite(GuiGraphicsExtractor g,Identifier sprite,int x,int y,int w,int h) {
        if(!enabled() || !sprite.getNamespace().equals("minecraft")) return false;
        String path=sprite.getPath();
        if(path.equals("hud/hotbar_selection")) return true;
        if(path.equals("hud/hotbar_offhand_left") || path.equals("hud/hotbar_offhand_right")) {
            int offset=path.endsWith("_left")?-3:3;
            OFFHAND.draw(g,x+offset,y,background(),false);return true;
        }
        if(!path.equals("hud/hotbar")) return false;
        var client=Minecraft.getInstance();
        if(!(client.getCameraEntity() instanceof net.minecraft.world.entity.player.Player player)) return false;
        int slot=player.getInventory().getSelectedSlot();
        long now=System.nanoTime();
        if(world!=client.level) {world=client.level;from=target=slot;changed=now;}
        float current=selection(now);
        if(slot!=target) {from=current;target=slot;changed=now;}
        current=selection(now);
        BAR.draw(g,x-2,y,background(),false);
        g.nextStratum();
        var pose=g.pose();pose.pushMatrix();pose.translate(x+current*20,y);
        SLOT.draw(g,0,0,VisualFeatures.color(UnsClient.STATS.option("customHotbarColor",3,VisualFeatures.PALETTE.length)),true);
        pose.popMatrix();g.nextStratum();
        return true;
    }
    public static void itemLabel(GuiGraphicsExtractor g, Font font, Component label, int y, int width, int color) {
        int screenWidth = g.guiWidth();
        int center = screenWidth / 2 - 80 + Math.round(selection(System.nanoTime()) * 20);
        int x = Math.clamp(center - width / 2, 5, Math.max(5, screenWidth - width - 5));
        if (UnsClient.STATS.flag("customHotbarItemNameBackground", true)) {
            float alpha = (color >>> 24) / 255f * backgroundOpacity() / 100f;
            int edge = VisualFeatures.color(UnsClient.STATS.option("customHotbarColor", 3, VisualFeatures.PALETTE.length));
            g.fill(x - 4, y - 3, x + width + 4, y + 11, CustomChat.alphaColor(0xff1a2430, alpha));
            g.outline(x - 4, y - 3, width + 8, 14, CustomChat.alphaColor(edge, alpha * .65f));
        }
        g.text(font, label, x, y, color, false);
    }
    private static float selection(long now) {
        if(!UnsClient.STATS.flag("customHotbarAnimation",true)) return target;
        float t=Math.clamp((now-changed)/150_000_000f,0,1);
        return from+(target-from)*(1-(1-t)*(1-t)*(1-t));
    }
    static int backgroundOpacity() {return Math.clamp(UnsClient.STATS.option("customHotbarOpacity",70,101),20,100);}
    private static int background() {return (Math.round(backgroundOpacity()*2.55f)<<24)|0x302d3e;}
    private static final class Art {
        private final DashboardTexture texture;
        private final int width,height;
        private int lastColor;
        private boolean ready;
        Art(String name,int width,int height) {texture=new DashboardTexture(name);this.width=width;this.height=height;}
        void draw(GuiGraphicsExtractor g,int x,int y,int color,boolean selected) {
            if(!ready || lastColor!=color) {
                texture.resize(width*4,height*4);
                var canvas=new SmoothCanvas();canvas.begin(texture.pixels(),width*4,height*4,4);
                if(selected) {
                    canvas.round(.5f,.5f,width-1,height-1,6,(color&0xffffff)|0x24000000);
                    canvas.stroke(.65f,.65f,width-1.3f,height-1.3f,6,.8f,(color&0xffffff)|0xbd000000);
                } else {
                    canvas.round(0,0,width,height,7,color);
                    canvas.stroke(.5f,.5f,width-1,height-1,7,.55f,0x426e6786);
                }
                canvas.end();texture.upload();lastColor=color;ready=true;
            }
            texture.draw(g,x,y,width,height,FilterMode.LINEAR);
        }
    }
    private CustomHotbar() {}
}
