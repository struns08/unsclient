package dev.uns.client.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import dev.uns.client.CustomChat;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.client.multiplayer.chat.GuiMessage;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;

import java.util.List;

@Mixin(ChatComponent.class)
abstract class CustomChatMixin {
    @Shadow private List<GuiMessage.Line> trimmedMessages;
    @Shadow private int getLineHeight() { throw new AssertionError(); }
    @Unique private GuiMessage uns$previous;
    @Unique private int uns$repeat;
    @Unique private int uns$renderTicks;
    @Unique private boolean uns$foreground;

    // Vanilla computes the row height separately for layout and drawing (including link hitboxes).
    @ModifyExpressionValue(method = {"getLineHeight",
        "extractRenderState(Lnet/minecraft/client/gui/components/ChatComponent$ChatGraphicsAccess;IILnet/minecraft/client/gui/components/ChatComponent$DisplayMode;)V"},
        at = @At(value = "INVOKE", target = "Ljava/lang/Double;doubleValue()D"), require = 2)
    private double uns$fontSpacing(double vanilla) {
        return CustomChat.lineSpacing(vanilla);
    }

    @Inject(method = "getScale", at = @At("HEAD"), cancellable = true)
    private void uns$scale(CallbackInfoReturnable<Double> result) {
        if (CustomChat.enabled()) result.setReturnValue(CustomChat.scale());
    }
    @Inject(method = "getWidth()I", at = @At("HEAD"), cancellable = true)
    private void uns$width(CallbackInfoReturnable<Integer> result) {
        if (CustomChat.enabled()) result.setReturnValue(CustomChat.width());
    }
    @Inject(method = "getLinesPerPage", at = @At("HEAD"), cancellable = true)
    private void uns$history(CallbackInfoReturnable<Integer> result) {
        if (CustomChat.enabled()) result.setReturnValue(CustomChat.lineLimit(getLineHeight()));
    }
    @Inject(method = "extractRenderState(Lnet/minecraft/client/gui/GuiGraphicsExtractor;Lnet/minecraft/client/gui/Font;IIILnet/minecraft/client/gui/components/ChatComponent$DisplayMode;Z)V", at = @At("HEAD"))
    private void uns$panel(GuiGraphicsExtractor g, Font font, int ticks, int x, int y,
                           ChatComponent.DisplayMode mode, boolean hovered, CallbackInfo ci) {
        uns$renderTicks = ticks;
        uns$foreground = mode.foreground;
        if (CustomChat.enabled()) CustomChat.panel(g, ticks, mode, trimmedMessages, getLineHeight());
    }
    @ModifyExpressionValue(method = "forEachLine", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/client/gui/components/ChatComponent$AlphaCalculator;calculate(Lnet/minecraft/client/multiplayer/chat/GuiMessage$Line;)F"))
    private float uns$fade(float vanilla, @Local GuiMessage.Line line) {
        if (!CustomChat.enabled() || uns$foreground || CustomChat.open()) return vanilla;
        return CustomChat.peek() ? 1f : CustomChat.alpha(uns$renderTicks - line.addedTime());
    }
    @ModifyArg(method = "lambda$extractRenderState$1", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/client/gui/components/ChatComponent$ChatGraphicsAccess;fill(IIIII)V"), index = 4)
    private static int uns$hideLineBackground(int color) {
        return CustomChat.enabled() ? 0 : color;
    }
    @ModifyVariable(method = "addMessageToDisplayQueue", at = @At("HEAD"), argsOnly = true)
    private GuiMessage uns$decorate(GuiMessage message) {
        if (!CustomChat.enabled()) return message;
        GuiMessage original = message;
        if (CustomChat.compact() && message.signature() == null && uns$previous != null
                && !trimmedMessages.isEmpty() && message.source() == uns$previous.source()
                && message.addedTime() - uns$previous.addedTime() <= 1200
                && message.content().equals(uns$previous.content())) {
            GuiMessage displayed = trimmedMessages.getFirst().parent();
            while (!trimmedMessages.isEmpty() && trimmedMessages.getFirst().parent() == displayed) {
                trimmedMessages.removeFirst();
            }
            message = new GuiMessage(message.addedTime(),
                message.content().copy().append(Component.literal(" (×" + (++uns$repeat) + ")").withColor(0xaebecb)),
                null, message.source(), message.tag());
        } else {
            uns$repeat = 1;
        }
        uns$previous = original;
        Component styled = Component.empty().withStyle(style -> style.withFont(CustomChat.face())).append(message.content());
        return new GuiMessage(message.addedTime(), styled, message.signature(), message.source(), message.tag());
    }
    @Inject(method = {"refreshTrimmedMessages", "clearMessages"}, at = @At("HEAD"))
    private void uns$resetCompact(CallbackInfo ci) {
        uns$previous = null;
        uns$repeat = 0;
    }
}
