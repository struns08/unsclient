package dev.uns.client;

import dev.uns.client.mixin.GuiGraphicsExtractorAccessor;
import org.joml.Matrix3x2f;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.item.TrackingItemStackRenderState;
import net.minecraft.client.renderer.state.gui.GuiItemRenderState;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

/** Renders pet item stacks at their requested HUD size instead of the inventory's 16px preview size. */
final class PetIconRenderer {
    private PetIconRenderer() {}

    static void render(GuiGraphicsExtractor graphics,ItemStack stack,int x,int y) {
        if(stack.isEmpty()) return;
        Minecraft client=Minecraft.getInstance();
        var state=new TrackingItemStackRenderState();
        client.getItemModelResolver().updateForTopItem(state,stack,ItemDisplayContext.GUI,
            client.level,client.player,0);
        state.setOversizedInGui(true);
        GuiGraphicsExtractorAccessor accessor=(GuiGraphicsExtractorAccessor)(Object)graphics;
        accessor.uns$getGuiRenderState().addItem(new GuiItemRenderState(
            new Matrix3x2f(graphics.pose()),state,x,y,null));
    }
}
