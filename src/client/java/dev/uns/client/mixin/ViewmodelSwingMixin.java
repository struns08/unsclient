// Adapted from NoFrills LivingEntityMixin (GPL-3.0), using 26.3's per-item duration method.
package dev.uns.client.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.uns.client.Viewmodel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Items;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(LivingEntity.class)
abstract class ViewmodelSwingMixin {
    @ModifyExpressionValue(method="getModifiedSwingDuration",at=@At(value="INVOKE",target="Lnet/minecraft/world/effect/MobEffectUtil;hasDigSpeed(Lnet/minecraft/world/entity/LivingEntity;)Z"))
    private boolean uns$haste(boolean original) {return Viewmodel.self((LivingEntity)(Object)this)&&Viewmodel.noHaste.value()?false:original;}
    @ModifyExpressionValue(method="getModifiedSwingDuration",at=@At(value="INVOKE",target="Lnet/minecraft/world/entity/LivingEntity;hasEffect(Lnet/minecraft/core/Holder;)Z"))
    private boolean uns$fatigue(boolean original) {return Viewmodel.self((LivingEntity)(Object)this)&&Viewmodel.noHaste.value()?false:original;}
    @ModifyReturnValue(method="getModifiedSwingDuration",at=@At("RETURN"))
    private int uns$duration(int original) {
        var self=(LivingEntity)(Object)this;
        if(Viewmodel.self(self)) {
            if(Viewmodel.noBowSwing.value()&&self.isHolding(Items.BOW))return 0;
            if(Viewmodel.speed.value()>0)return (int)Viewmodel.speed.value();
        }
        return original;
    }
}
