package dev.uns.client.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.uns.client.ProgrammableFarmer;
import dev.uns.client.RedSandFarmer;
import net.minecraft.client.KeyMapping;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(KeyMapping.class)
abstract class FarmerKeyMixin {
    @ModifyReturnValue(method = "isDown", at = @At("RETURN"))
    private boolean uns$farmerInput(boolean physical) {
        if (physical) return true;
        KeyMapping key = (KeyMapping)(Object)this;
        return ProgrammableFarmer.holds(key) || RedSandFarmer.holds(key);
    }
}
