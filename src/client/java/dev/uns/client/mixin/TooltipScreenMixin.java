package dev.uns.client.mixin;

import dev.uns.client.TooltipScroll;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Screen.class)
abstract class TooltipScreenMixin {
    @Inject(method="extractRenderStateWithTooltipAndSubtitles",at=@At("HEAD"))
    private void uns$beginTooltipFrame(GuiGraphicsExtractor g,int x,int y,float delta,CallbackInfo ci) {
        TooltipScroll.beginFrame((Screen)(Object)this);
    }
}
