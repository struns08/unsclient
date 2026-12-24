package dev.uns.client.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import dev.uns.client.HeldItemVisuals;
import net.minecraft.client.renderer.FirstPersonHandsAndItemsRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.state.level.FirstPersonHandsAndItemsRenderState;
import net.minecraft.client.renderer.state.level.PlayerRenderState;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(FirstPersonHandsAndItemsRenderer.class)
abstract class HeldItemVisualsMixin {
    @ModifyVariable(method="submitArmWithItem",at=@At("HEAD"),argsOnly=true,ordinal=2)
    private float uns$visualSwingProgress(float vanilla, @Local(argsOnly=true) InteractionHand hand) {
        return HeldItemVisuals.swingProgress(hand, vanilla);
    }

    @ModifyExpressionValue(method="submitArmWithItem",at=@At(value="FIELD",
        target="Lnet/minecraft/client/renderer/entity/state/AvatarRenderState;currentSwing:Lnet/minecraft/world/entity/LivingEntity$SwingDescription;"))
    private LivingEntity.SwingDescription uns$visualSwingType(LivingEntity.SwingDescription vanilla,
            @Local(argsOnly=true) InteractionHand hand) {
        return HeldItemVisuals.swingDescription(hand, vanilla);
    }

    @Inject(method="submitArmWithItem",at=@At(value="INVOKE",target="Lcom/mojang/blaze3d/vertex/PoseStack;pushPose()V",shift=At.Shift.AFTER,ordinal=0))
    private void uns$heldItem(PlayerRenderState player,FirstPersonHandsAndItemsRenderState state,float partialTick,
            float pitch,InteractionHand hand,float swing,ItemStack item,float equip,PoseStack pose,
            SubmitNodeCollector collector,int light,CallbackInfo ci) {
        if(!item.isEmpty()) HeldItemVisuals.transform(pose,hand);
    }
    // Scale after the vanilla hand placement, around the item rather than the camera.
    @Inject(method="submitArmWithItem",at=@At(value="INVOKE",target="Lnet/minecraft/client/renderer/item/ItemStackRenderState;submit(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;III)V"))
    private void uns$itemSize(PlayerRenderState player,FirstPersonHandsAndItemsRenderState state,float partialTick,
            float pitch,InteractionHand hand,float swing,ItemStack item,float equip,PoseStack pose,
            SubmitNodeCollector collector,int light,CallbackInfo ci) {
        HeldItemVisuals.scale(pose,hand);
    }
}
