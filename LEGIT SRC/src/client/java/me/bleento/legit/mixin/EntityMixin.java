package me.bleento.legit.mixin;

import me.bleento.legit.client.controllers.FreelookController;
import me.bleento.legit.client.util.RenderLivingEntityHelper;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Entity.class)
public class EntityMixin {
    @Inject(method = "isGlowing", at = @At("RETURN"), cancellable = true)
    private void onIsGlowing(CallbackInfoReturnable<Boolean> cir) {
        if (!cir.getReturnValue()) {
            if (RenderLivingEntityHelper.shouldGlow((Entity) (Object) this)) {
                cir.setReturnValue(true);
            }
        }
    }

    @Inject(method = "getTeamColorValue", at = @At("RETURN"), cancellable = true)
    private void onGetTeamColorValue(CallbackInfoReturnable<Integer> cir) {
        Integer color = RenderLivingEntityHelper.getEntityGlowColor((Entity) (Object) this);
        if (color != null) {
            cir.setReturnValue(color);
        }
    }
    @Inject(method = "changeLookDirection", at = @At("HEAD"), cancellable = true)
    private void onChangeLookDirection(double dx, double dy, CallbackInfo ci) {
        if (!((Object) this instanceof ClientPlayerEntity)) return;

        if (FreelookController.enabled) {
            FreelookController.addRotation(
                    (float)(dx * 0.15D),
                    (float)(dy * 0.15D)
            );
            ci.cancel();
        }
    }
}
