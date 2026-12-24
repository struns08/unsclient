package dev.uns.client.mixin;

import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import dev.uns.client.CustomHotbar;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.Hud;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(Hud.class)
abstract class CustomHotbarMixin {
    @Redirect(method="extractItemHotbar",at=@At(value="INVOKE",target="Lnet/minecraft/client/gui/GuiGraphicsExtractor;blitSprite(Lcom/mojang/renderpearl/api/pipeline/RenderPipeline;Lnet/minecraft/resources/Identifier;IIII)V"))
    private void uns$hotbarArtwork(GuiGraphicsExtractor g,RenderPipeline pipeline,Identifier sprite,int x,int y,int w,int h) {
        if(!CustomHotbar.sprite(g,sprite,x,y,w,h)) g.blitSprite(pipeline,sprite,x,y,w,h);
    }
}
