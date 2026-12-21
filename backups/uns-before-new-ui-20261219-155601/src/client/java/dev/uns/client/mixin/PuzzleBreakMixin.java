package dev.uns.client.mixin;

import dev.uns.client.MiningFeatures;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.core.BlockPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(MultiPlayerGameMode.class)
abstract class PuzzleBreakMixin {
    @Inject(method="destroyBlock",at=@At("RETURN"))
    private void uns$broken(BlockPos pos,CallbackInfoReturnable<Boolean> cir) {
        if(cir.getReturnValue()) MiningFeatures.blockBroken(pos);
    }
}
