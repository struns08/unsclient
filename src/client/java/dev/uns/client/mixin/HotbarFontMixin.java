package dev.uns.client.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.uns.client.CustomChat;
import dev.uns.client.CustomHotbar;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.Hud;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Hud.class)
abstract class HotbarFontMixin {
    @Inject(method = "extractItemHotbar", at = @At("HEAD"))
    private void uns$beginBar(GuiGraphicsExtractor g, DeltaTracker delta, CallbackInfo ci) {
        CustomChat.hotbarFont(CustomChat.enabled() || dev.uns.client.CustomHotbar.enabled());
    }
    @Inject(method = "extractItemHotbar", at = @At("RETURN"))
    private void uns$endBar(GuiGraphicsExtractor g, DeltaTracker delta, CallbackInfo ci) {
        CustomChat.hotbarFont(false);
    }
    @Inject(method = "extractSelectedItemName", at = @At("HEAD"))
    private void uns$beginName(GuiGraphicsExtractor g, CallbackInfo ci) {
        CustomChat.hotbarFont(CustomChat.enabled() || dev.uns.client.CustomHotbar.enabled());
    }
    @Inject(method = "extractSelectedItemName", at = @At("RETURN"))
    private void uns$endName(GuiGraphicsExtractor g, CallbackInfo ci) {
        CustomChat.hotbarFont(false);
    }
    @WrapOperation(method = "extractSelectedItemName", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;textWithBackdrop(Lnet/minecraft/client/gui/Font;Lnet/minecraft/network/chat/Component;IIII)V"), require = 0)
    private void uns$itemLabel(GuiGraphicsExtractor g, Font font, Component label, int x, int y,
                               int width, int color, Operation<Void> original) {
        if (CustomHotbar.enabled()) CustomHotbar.itemLabel(g, font, label, y, width, color);
        else original.call(g, font, label, x, y, width, color);
    }
}
