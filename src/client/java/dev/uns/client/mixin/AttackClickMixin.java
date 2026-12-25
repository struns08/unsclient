package dev.uns.client.mixin;

import dev.uns.client.HeldItemVisuals;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Minecraft.class)
abstract class AttackClickMixin {
    // Only the keyAttack.consumeClick() loop calls startAttack here. Holding uses continueAttack.
    @Inject(method="handleKeybinds", at=@At(value="INVOKE",
        target="Lnet/minecraft/client/Minecraft;startAttack()Z", shift=At.Shift.AFTER))
    private void uns$resetSwingOnClick(CallbackInfo ci) {
        HeldItemVisuals.onAttackClick();
    }
}
