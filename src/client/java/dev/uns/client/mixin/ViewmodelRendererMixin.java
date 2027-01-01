// Adapted from NoFrills ItemInHandRendererMixin (GPL-3.0), mapped to Minecraft 26.3.
package dev.uns.client.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.vertex.PoseStack;
import dev.uns.client.Viewmodel;
import net.minecraft.client.renderer.FirstPersonHandsAndItemsRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.state.level.FirstPersonHandsAndItemsRenderState;
import net.minecraft.client.renderer.state.level.PlayerRenderState;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(FirstPersonHandsAndItemsRenderer.class)
abstract class ViewmodelRendererMixin {
    @Inject(method="submitArmWithItem",at=@At(value="INVOKE",target="Lcom/mojang/blaze3d/vertex/PoseStack;pushPose()V",shift=At.Shift.AFTER))
    private void uns$offset(PlayerRenderState player,FirstPersonHandsAndItemsRenderState state,float partial,float pitch,InteractionHand hand,float attack,ItemStack item,float height,PoseStack pose,SubmitNodeCollector collector,int light,CallbackInfo ci) {
        Viewmodel.itemOffset(pose,hand,item.isEmpty());
    }
    @Inject(method="submitArmWithItem",at=@At(value="INVOKE",target="Lnet/minecraft/client/renderer/item/ItemStackRenderState;submit(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;III)V"))
    private void uns$item(PlayerRenderState player,FirstPersonHandsAndItemsRenderState state,float partial,float pitch,InteractionHand hand,float attack,ItemStack item,float height,PoseStack pose,SubmitNodeCollector collector,int light,CallbackInfo ci) {
        Viewmodel.rotateAndScale(pose);
    }
    @Inject(method="renderPlayerArm",at=@At("HEAD"))
    private void uns$handOffset(PoseStack pose,SubmitNodeCollector collector,int light,float height,float attack,HumanoidArm arm,PlayerRenderState player,CallbackInfo ci) {
        if(Viewmodel.enabled()&&Viewmodel.applyToHand.value())Viewmodel.offset(pose,arm==HumanoidArm.RIGHT);
    }
    @Inject(method="renderPlayerArm",at=@At(value="INVOKE",target="Lnet/minecraft/client/renderer/FirstPersonHandsAndItemsRenderer;renderPlayerHand(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;ILnet/minecraft/world/entity/HumanoidArm;Lnet/minecraft/client/renderer/state/level/PlayerRenderState;)V"))
    private void uns$hand(PoseStack pose,SubmitNodeCollector collector,int light,float height,float attack,HumanoidArm arm,PlayerRenderState player,CallbackInfo ci) {
        if(Viewmodel.applyToHand.value())Viewmodel.rotateAndScale(pose);
    }
    @WrapOperation(method="swingArm",at=@At(value="INVOKE",target="Lcom/mojang/blaze3d/vertex/PoseStack;translate(FFF)V",ordinal=0))
    private void uns$swingOffset(PoseStack pose,float x,float y,float z,Operation<Void> original) {
        if(Viewmodel.enabled())original.call(pose,x*Viewmodel.swingX.valueFloat(),y*Viewmodel.swingY.valueFloat(),z*Viewmodel.swingZ.valueFloat());
        else original.call(pose,x,y,z);
    }
}
