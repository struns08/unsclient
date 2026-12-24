package dev.uns.client.mixin;

import dev.uns.client.CustomFontAtlases;
import net.minecraft.client.gui.font.GlyphRenderTypes;
import net.minecraft.client.gui.font.glyphs.BakedSheetGlyph;
import net.minecraft.network.chat.Style;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArgs;
import org.spongepowered.asm.mixin.injection.invoke.arg.Args;

@Mixin(BakedSheetGlyph.class)
abstract class CustomBoldGlyphMixin {
    @Shadow @Final private GlyphRenderTypes renderTypes;

    @ModifyArgs(method = "createGlyph", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/client/gui/font/glyphs/BakedSheetGlyph$GlyphInstance;<init>(FFIILnet/minecraft/client/gui/font/glyphs/BakedSheetGlyph;Lnet/minecraft/network/chat/Style;FF)V"))
    private void uns$styleTrueTypeGlyph(Args args) {
        if (renderTypes.guiPipeline() != CustomFontAtlases.SMOOTH_TEXT) return;
        Style style = args.get(5);
        // These faces already have bold outlines. Avoid stamping an offset duplicate over them.
        if (style.isBold()) {
            args.set(5, style.withBold(false));
            args.set(6, 0f);
        }
        float shadowOffset = args.get(7);
        args.set(7, shadowOffset * .5f);
    }
}
