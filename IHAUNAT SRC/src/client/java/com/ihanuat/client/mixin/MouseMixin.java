package com.ihanuat.client.mixin;

import com.ihanuat.client.controllers.*;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(net.minecraft.client.MouseHandler.class)
public class MouseMixin {
    //Does orbit distance changes for freelook mode and disables hotbar changes using scroll wheel
    @Inject(method = "onScroll", at = @At("HEAD"), cancellable = true)
    private void onMouseScroll(long window, double horizontal, double vertical, CallbackInfo ci) {
        if (FreelookController.enabled) {
            double targetOrbitDistance = FreelookController.targetOrbitDistance;
            targetOrbitDistance += -vertical * 1;
            if (targetOrbitDistance > 1.0 && targetOrbitDistance < 20) FreelookController.targetOrbitDistance = targetOrbitDistance;
            ci.cancel();
        }
    }
}
