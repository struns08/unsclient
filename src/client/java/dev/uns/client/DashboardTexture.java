package dev.uns.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.textures.FilterMode;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;
import java.nio.ByteOrder;

/** Owns the dashboard's antialiased texture and releases it when the screen closes. */
final class DashboardTexture implements AutoCloseable {
    private final Identifier id;
    DashboardTexture() { this("dashboard_runtime"); }
    DashboardTexture(String name) { id=Identifier.fromNamespaceAndPath("uns",name); }
    private DynamicTexture texture;
    private int[] argb,rgba;
    private int width,height;

    void resize(int width, int height) {
        if (texture!=null && this.width==width && this.height==height) return;
        close();
        this.width=width;this.height=height;
        argb = new int[width*height];
        rgba = new int[width*height];
        texture = new DynamicTexture("Uns dashboard",width,height,false);
        Minecraft.getInstance().getTextureManager().register(id,texture);
    }
    int[] pixels() { return argb; }
    int width() { return width; }
    int height() { return height; }
    void upload() {
        for(int i=0;i<argb.length;i++) {
            int p=argb[i];
            rgba[i]=(p&0xff00ff00)|((p&0xff)<<16)|((p>>>16)&0xff);
        }
        texture.getPixels().getPixelBytes().order(ByteOrder.LITTLE_ENDIAN).asIntBuffer().put(rgba);
        texture.upload();
    }
    void draw(GuiGraphicsExtractor graphics,int x,int y,int width,int height) {
        draw(graphics,x,y,width,height,FilterMode.NEAREST);
    }
    void draw(GuiGraphicsExtractor graphics,int x,int y,int width,int height,float opacity) {
        if(opacity>=.999f) {draw(graphics,x,y,width,height);return;}
        int alpha=Math.round(Math.clamp(opacity,0f,1f)*255);if(alpha<=0) return;
        graphics.blit(net.minecraft.client.renderer.RenderPipelines.GUI_TEXTURED,id,x,y,0f,0f,
            width,height,this.width,this.height,this.width,this.height,(alpha<<24)|0xffffff);
    }
    void draw(GuiGraphicsExtractor graphics,int x,int y,int width,int height,FilterMode filter) {
        var sampler=RenderSystem.getSamplerCache().getClampToEdge(filter);
        // The extractor takes u0, u1, v0, v1 in that order.
        graphics.blit(texture.getTextureView(),sampler,x,y,x+width,y+height,0,1,0,1);
    }
    @Override public void close() {
        if(texture!=null) Minecraft.getInstance().getTextureManager().release(id);
        texture=null; argb=null; rgba=null; width=height=0;
    }
}
