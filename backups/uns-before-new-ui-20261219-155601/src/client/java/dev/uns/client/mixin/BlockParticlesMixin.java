package dev.uns.client.mixin;

import dev.uns.client.VisualFeatures;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientLevel.class)
abstract class BlockParticlesMixin {
    @Inject(method="addDestroyBlockEffect",at=@At("HEAD"),cancellable=true)
    private void uns$particles(BlockPos pos,BlockState state,CallbackInfo ci) {
        if(VisualFeatures.hideParticles()) ci.cancel();
    }
}
