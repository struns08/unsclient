package me.bleento.legit.mixin;

import me.bleento.legit.client.assets.enums.MiningScriptState;
import me.bleento.legit.client.controllers.FreelookController;
import me.bleento.legit.client.controllers.MiningController;
import me.bleento.legit.client.controllers.PlayerController;
import me.bleento.legit.client.util.NotificationManager;
import net.minecraft.client.input.MouseInput;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(net.minecraft.client.Mouse.class)
public class MouseMixin {
    //Does orbit distance changes for freelook mode and disables hotbar changes using scroll wheel
    @Inject(method = "onMouseScroll", at = @At("HEAD"), cancellable = true)
    private void onMouseScroll(long window, double horizontal, double vertical, CallbackInfo ci) {
        if (FreelookController.enabled) {
            double targetOrbitDistance = FreelookController.targetOrbitDistance;
            targetOrbitDistance += -vertical * 1;
            if (targetOrbitDistance > 1.0 && targetOrbitDistance < 20) FreelookController.targetOrbitDistance = targetOrbitDistance;
            ci.cancel();
        }
        if(!FreelookController.enabled && MiningController.currentScriptState != MiningScriptState.NONE)
        {
            NotificationManager.show("§e⚠ Mouse inputs disabled while script is active!", 3);
            ci.cancel();
        }
    }
    @Inject(method = "onMouseButton", at = @At("HEAD"), cancellable = true)
    private void onMouseButton(long window, MouseInput input, int action, CallbackInfo ci) {
        if (action == 1 && MiningController.currentScriptState != MiningScriptState.NONE) {
            if (PlayerController.minecraftClient.currentScreen != null) return;
            NotificationManager.show("§e⚠ Mouse inputs disabled while script is active!", 3);
            ci.cancel();
        }
    }
}
