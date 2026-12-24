package dev.uns.client.mixin;

import dev.uns.client.Zoom;
import net.minecraft.client.Camera;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Camera.class)
abstract class ZoomCameraMixin {
    @Inject(method="calculateFov",at=@At("RETURN"),cancellable=true)
    private void uns$zoom(float partialTick,CallbackInfoReturnable<Float> cir) {
        cir.setReturnValue(Zoom.fov(cir.getReturnValue()));
    }
}
