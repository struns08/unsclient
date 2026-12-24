package dev.uns.client.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import dev.uns.client.EntityGlow;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Vanilla skips invisible bodies. Submit a transparent model so Render Chest can outline it. */
@Mixin(LivingEntityRenderer.class)
abstract class InvisibleOutlineMixin {
    private static final String UNS_SUBMIT="submit(Lnet/minecraft/client/renderer/entity/state/LivingEntityRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/renderer/state/level/CameraRenderState;)V";

    @ModifyExpressionValue(method=UNS_SUBMIT,at=@At(value="FIELD",target="Lnet/minecraft/client/renderer/entity/state/LivingEntityRenderState;isInvisibleToPlayer:Z"))
    private boolean uns$submitInvisible(boolean hidden,@Local(argsOnly=true) LivingEntityRenderState state) {
        return hidden && !state.getDataOrDefault(EntityGlow.INVISIBLE_OUTLINE,false);
    }

    @ModifyExpressionValue(method=UNS_SUBMIT,at=@At(value="INVOKE",target="Lnet/minecraft/client/renderer/entity/LivingEntityRenderer;getModelTint(Lnet/minecraft/client/renderer/entity/state/LivingEntityRenderState;)I"))
    private int uns$keepInvisible(int tint,@Local(argsOnly=true) LivingEntityRenderState state) {
        return state.isInvisibleToPlayer && state.getDataOrDefault(EntityGlow.INVISIBLE_OUTLINE,false)?0:tint;
    }
}
