package dev.uns.client.mixin;

import dev.uns.client.HeldItemVisuals;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.component.SwingAnimation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LivingEntity.class)
abstract class SwingSpeedMixin {
    @Inject(method="swing",at=@At("RETURN"))
    private void uns$startVisualSwing(InteractionHand hand, SwingAnimation animation, boolean broadcast,
                                      CallbackInfoReturnable<Boolean> result) {
        if (result.getReturnValue()) HeldItemVisuals.startSwing((LivingEntity)(Object)this, hand, animation);
    }
}
