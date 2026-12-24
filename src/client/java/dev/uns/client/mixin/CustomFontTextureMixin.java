package dev.uns.client.mixin;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.textures.FilterMode;
import dev.uns.client.CustomFontAtlases;
import net.minecraft.client.gui.font.FontTexture;
import net.minecraft.client.gui.font.GlyphRenderTypes;
import net.minecraft.client.renderer.texture.AbstractTexture;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.function.Supplier;

@Mixin(FontTexture.class)
abstract class CustomFontTextureMixin extends AbstractTexture {
    @Inject(method = "<init>", at = @At("RETURN"))
    private void uns$smoothCustomFont(Supplier<String> label, GlyphRenderTypes renderTypes,
                                      boolean colored, CallbackInfo ci) {
        // GlyphStitcher labels each atlas with its font ID followed by the page number.
        if (colored) return;
        if (CustomFontAtlases.isCustom(label.get())) {
            sampler = RenderSystem.getSamplerCache().getRepeat(FilterMode.LINEAR);
        }
    }
}
