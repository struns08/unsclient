package com.ihanuat.client.mixin;

import com.ihanuat.client.controllers.*;
import com.ihanuat.client.utils.ESPHelper;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Entity.class)
public class EntityMixin {
    @Inject(method = "isCurrentlyGlowing", at = @At("RETURN"), cancellable = true)
        private void onIsCurrentlyGlowing(CallbackInfoReturnable<Boolean> cir) {
            if (!cir.getReturnValue()) {
                Entity self = (Entity) (Object) this;
                if (ESPHelper.shouldGlow(self)) {
                    cir.setReturnValue(true);
                }
            }
        }

    @Inject(method = "turn", at = @At("HEAD"), cancellable = true)
    private void onTurn(double dx, double dy, CallbackInfo ci) {
        if (!((Object) this instanceof LocalPlayer)) return;
        if (FreelookController.enabled) {
            FreelookController.addRotation(
                    (float)(dx * 0.15D),
                    (float)(dy * 0.15D)
            );
            ci.cancel();
        }
    }
}