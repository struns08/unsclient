// NoFrills' doubled restart threshold, applied to the stored duration in Minecraft 26.3.
package dev.uns.client.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.uns.client.Viewmodel;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(LivingEntity.SwingState.class)
abstract class ViewmodelSwingStateMixin {
    @ModifyExpressionValue(method="startIfAble",at=@At(value="FIELD",target="Lnet/minecraft/world/entity/LivingEntity$SwingDescription;durationTicks:I"))
    private int uns$fullSwingThreshold(int original) {
        var player=Minecraft.getInstance().player;
        if(Viewmodel.enabled()&&Viewmodel.noSwingReset.value()&&player!=null
            &&((ViewmodelSwingAccessor)player).uns$viewmodelSwingState()==(Object)this)return original*2;
        return original;
    }
}
