package dev.uns.client.mixin;

import dev.uns.client.ExperimentSolver;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(AbstractContainerMenu.class)
abstract class ExperimentUpdateMixin {
    @Inject(method="setItem",at=@At("TAIL"))
    private void uns$slot(int slot,int stateId,ItemStack stack,CallbackInfo ci) {
        ExperimentSolver.slotChanged((AbstractContainerMenu)(Object)this,slot,stack);
    }
}
