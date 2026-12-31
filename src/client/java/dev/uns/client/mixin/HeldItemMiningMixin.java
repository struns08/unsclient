package dev.uns.client.mixin;

import dev.uns.client.HeldItemVisuals;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(MultiPlayerGameMode.class)
abstract class HeldItemMiningMixin {
    @Shadow private int destroyDelay;
    @Shadow private boolean isDestroying;
    @Unique private int uns$continuing;

    @WrapMethod(method="startDestroyBlock")
    private boolean uns$beginVisualBlock(BlockPos pos,Direction face,Operation<Boolean> original){
        boolean accepted=original.call(pos,face);
        // continueDestroyBlock can call startDestroyBlock internally. Count the
        // outer operation once, including instant breaks at the same position.
        if(uns$continuing==0)uns$trackVisualBlock(pos,accepted);
        return accepted;
    }

    @WrapMethod(method="continueDestroyBlock")
    private boolean uns$continueVisualBlock(BlockPos pos,Direction face,Operation<Boolean> original){
        boolean mayMine=destroyDelay<=0;
        uns$continuing++;
        try{
            boolean accepted=original.call(pos,face);
            // Vanilla returns true during its post-break delay too. That is not
            // a new mining stroke and must not repeatedly restart the model.
            if(mayMine)uns$trackVisualBlock(pos,accepted);
            return accepted;
        }finally{uns$continuing--;}
    }

    @Unique private void uns$trackVisualBlock(BlockPos pos,boolean accepted){
        if(accepted)HeldItemVisuals.onMiningBlock(pos);
        if(!isDestroying)HeldItemVisuals.clearMiningBlock();
    }

    @Inject(method = "stopDestroyBlock", at = @At("HEAD"))
    private void uns$clearMiningTarget(CallbackInfo ci) {
        if(uns$continuing==0)HeldItemVisuals.clearMiningBlock();
    }
}
