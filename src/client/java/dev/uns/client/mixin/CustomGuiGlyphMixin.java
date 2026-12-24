package dev.uns.client.mixin;

import com.mojang.renderpearl.api.textures.FilterMode;
import dev.uns.client.CustomFontAtlases;
import net.minecraft.client.gui.font.TextRenderable;
import net.minecraft.client.renderer.state.gui.GlyphRenderState;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

@Mixin(GlyphRenderState.class)
abstract class CustomGuiGlyphMixin {
    @Shadow @Final private TextRenderable renderable;

    @ModifyArg(method = "textureSetup", at = @At(value = "INVOKE",
        target = "Lcom/mojang/blaze3d/systems/SamplerCache;getClampToEdge(Lcom/mojang/renderpearl/api/textures/FilterMode;)Lcom/mojang/renderpearl/api/textures/GpuSampler;"))
    private FilterMode uns$smoothGuiText(FilterMode filter) {
        return renderable.guiPipeline() == CustomFontAtlases.SMOOTH_TEXT ? FilterMode.LINEAR : filter;
    }
}
