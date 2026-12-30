package dev.uns.client.mixin;

import dev.uns.client.MiningFeatures;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.core.BlockPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(MultiPlayerGameMode.class)
abstract class PuzzleBreakMixin {
    @Inject(method={"startDestroyBlock","continueDestroyBlock"},at=@At("HEAD"))
    private void uns$chopping(BlockPos pos,net.minecraft.core.Direction face,CallbackInfoReturnable<Boolean> cir) {
        dev.uns.client.TreeRegrowth.attacking(pos);
    }
    @Unique private net.minecraft.world.level.block.state.BlockState uns$beforeBreak;
    @Inject(method="destroyBlock",at=@At("HEAD"))
    private void uns$captureLog(BlockPos pos,CallbackInfoReturnable<Boolean> cir) {
        var level=net.minecraft.client.Minecraft.getInstance().level;
        uns$beforeBreak=level==null || !dev.uns.client.TreeRegrowth.enabled()?null:level.getBlockState(pos);
    }
    @Inject(method="destroyBlock",at=@At("RETURN"))
    private void uns$broken(BlockPos pos,CallbackInfoReturnable<Boolean> cir) {
        if(cir.getReturnValue()) {
            if(uns$beforeBreak!=null) dev.uns.client.TreeRegrowth.broken(pos,uns$beforeBreak);
            MiningFeatures.blockBroken(pos);
            dev.uns.client.MiningAreaOverlays.blockChanged(pos);
        }
    }
}
