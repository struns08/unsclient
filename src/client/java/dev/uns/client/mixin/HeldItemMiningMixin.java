package dev.uns.client.mixin;

import dev.uns.client.HeldItemVisuals;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(MultiPlayerGameMode.class)
abstract class HeldItemMiningMixin {
    @Inject(method = {"startDestroyBlock", "continueDestroyBlock"}, at = @At("RETURN"))
    private void uns$restartOnMiningTarget(BlockPos pos, Direction face, CallbackInfoReturnable<Boolean> result) {
        if (result.getReturnValueZ()) HeldItemVisuals.onMiningBlock(pos);
    }

    @Inject(method = "stopDestroyBlock", at = @At("HEAD"))
    private void uns$clearMiningTarget(CallbackInfo ci) {
        HeldItemVisuals.clearMiningBlock();
    }
}
