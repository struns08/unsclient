package dev.uns.client.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import dev.uns.client.CustomFontAtlases;
import net.minecraft.client.gui.font.GlyphRenderTypes;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(GlyphRenderTypes.class)
abstract class CustomGlyphRenderTypesMixin {
    // Select the pipeline once per TrueType page. Colored fallback symbols stay untouched.
    @ModifyExpressionValue(method = "createForGrayscaleTexture", at = @At(value = "FIELD",
        target = "Lnet/minecraft/client/renderer/RenderPipelines;GUI_TEXT_GRAYSCALE:Lcom/mojang/renderpearl/api/pipeline/RenderPipeline;"))
    private static RenderPipeline uns$fontPipeline(RenderPipeline vanilla, Identifier atlas) {
        return CustomFontAtlases.isCustom(atlas) ? CustomFontAtlases.SMOOTH_TEXT : vanilla;
    }
}
