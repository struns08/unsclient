package dev.uns.client.mixin;

import dev.uns.client.VisualFeatures;
import net.minecraft.client.gui.Hud;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(Hud.class)
abstract class HudActionBarMixin {
    @ModifyVariable(method="setOverlayMessage",at=@At("HEAD"),argsOnly=true)
    private Component uns$filterStatus(Component message) {
        return VisualFeatures.filterActionBar(message);
    }
}
