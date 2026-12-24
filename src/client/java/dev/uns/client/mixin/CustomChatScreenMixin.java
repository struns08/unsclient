package dev.uns.client.mixin;

import dev.uns.client.CustomChat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.input.MouseButtonEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;
import org.spongepowered.asm.mixin.injection.invoke.arg.Args;

@Mixin(ChatScreen.class)
abstract class CustomChatScreenMixin {
    @ModifyArg(method = "init", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/client/gui/screens/ChatScreen$1;<init>(Lnet/minecraft/client/gui/screens/ChatScreen;Lnet/minecraft/client/gui/Font;IIIILnet/minecraft/network/chat/Component;)V"), index = 4)
    private int uns$inputWidth(int width) {
        return CustomChat.enabled() ? (int)((width + 4) / CustomChat.scale()) - 4 : width;
    }
    // Keep the draw call available for other chat mods that redirect it.
    @ModifyArgs(method = "extractRenderState", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;fill(IIIII)V", ordinal = 0), require = 0)
    private void uns$inputBackground(Args args) {
        if (!CustomChat.enabled()) return;
        int height = Minecraft.getInstance().getWindow().getGuiScaledHeight();
        int vanillaTop = args.get(1);
        args.set(1, (int)(height + (vanillaTop - height) * CustomChat.scale()));
        args.set(4, CustomChat.alphaColor(0xff111a23, CustomChat.opacity() / 100f));
    }
    @Inject(method = "extractRenderState", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/client/gui/screens/Screen;extractRenderState(Lnet/minecraft/client/gui/GuiGraphicsExtractor;IIF)V"))
    private void uns$scaleInput(GuiGraphicsExtractor g, int x, int y, float delta, CallbackInfo ci) {
        if (!CustomChat.enabled()) return;
        float scale = (float)CustomChat.scale();
        g.pose().pushMatrix().translate(0, g.guiHeight() * (1 - scale)).scale(scale);
    }
    @Inject(method = "extractRenderState", at = @At("RETURN"))
    private void uns$restoreInput(GuiGraphicsExtractor g, int x, int y, float delta, CallbackInfo ci) {
        if (CustomChat.enabled()) g.pose().popMatrix();
    }
    @ModifyArgs(method = "extractRenderState", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/client/gui/screens/Screen;extractRenderState(Lnet/minecraft/client/gui/GuiGraphicsExtractor;IIF)V"))
    private void uns$inputHover(Args args) { uns$unscaleHover(args); }
    @ModifyArgs(method = "extractRenderState", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/client/gui/components/CommandSuggestions;extractRenderState(Lnet/minecraft/client/gui/GuiGraphicsExtractor;II)V"))
    private void uns$suggestionHover(Args args) { uns$unscaleHover(args); }
    private static void uns$unscaleHover(Args args) {
        if (!CustomChat.enabled()) return;
        int x = args.get(1), y = args.get(2);
        args.set(1, (int)(x / CustomChat.scale()));
        args.set(2, (int)uns$unscaleY(y));
    }
    @ModifyArg(method = "mouseClicked", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/client/gui/components/CommandSuggestions;mouseClicked(Lnet/minecraft/client/input/MouseButtonEvent;)Z"))
    private MouseButtonEvent uns$suggestionClick(MouseButtonEvent event) { return uns$unscaleClick(event); }
    @ModifyArg(method = "mouseClicked", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/client/gui/screens/Screen;mouseClicked(Lnet/minecraft/client/input/MouseButtonEvent;Z)Z"))
    private MouseButtonEvent uns$inputClick(MouseButtonEvent event) { return uns$unscaleClick(event); }
    private static MouseButtonEvent uns$unscaleClick(MouseButtonEvent event) {
        if (!CustomChat.enabled()) return event;
        return new MouseButtonEvent(event.x()/CustomChat.scale(), uns$unscaleY(event.y()), event.buttonInfo());
    }
    private static double uns$unscaleY(double y) {
        int h = Minecraft.getInstance().getWindow().getGuiScaledHeight();
        return h + (y - h) / CustomChat.scale();
    }
}
