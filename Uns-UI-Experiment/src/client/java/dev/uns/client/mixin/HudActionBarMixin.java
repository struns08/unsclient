package dev.uns.client.mixin;

import dev.uns.client.VisualFeatures;
import net.minecraft.client.gui.Hud;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Hud.class)
abstract class HudActionBarMixin {
    @Inject(method="setOverlayMessage",at=@At("HEAD"))
    private void uns$status(Component message,boolean animate,CallbackInfo ci) {
        VisualFeatures.actionBar(message.getString());
    }
}
