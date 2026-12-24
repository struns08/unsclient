package dev.uns.client.mixin;

import dev.uns.client.DrillFuelAlerts;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ItemStack.class)
abstract class DrillFuelItemBarMixin {
    @Inject(method="isBarVisible",at=@At("HEAD"),cancellable=true)
    private void uns$hideFuelBar(CallbackInfoReturnable<Boolean> cir) {
        if(DrillFuelAlerts.hideDurabilityBar((ItemStack)(Object)this)) cir.setReturnValue(false);
    }
}
