package dev.uns.client.mixin;

import dev.uns.client.UnsClient;
import net.minecraft.client.renderer.ScreenEffectRenderer;
import net.minecraft.client.renderer.state.level.PlayerRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(ScreenEffectRenderer.class)
abstract class FireOverlayMixin {
    @Redirect(method="submit",at=@At(value="FIELD",
        target="Lnet/minecraft/client/renderer/state/level/PlayerRenderState;isOnFire:Z"))
    private boolean uns$hideFireOverlay(PlayerRenderState state) {
        return !UnsClient.STATS.flag("hidePlayerFire",false) && state.isOnFire;
    }
}
