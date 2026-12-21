package dev.uns.client.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.uns.client.UnsClient;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.layers.PlayerItemInHandLayer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Keep the vanilla hand layer when the local third-person body is hidden. */
@Mixin(LivingEntityRenderer.class)
abstract class HiddenAvatarLayersMixin {
    private static final String UNS_SUBMIT="submit(Lnet/minecraft/client/renderer/entity/state/LivingEntityRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/renderer/state/level/CameraRenderState;)V";
    private static boolean uns$handOnly(EntityRenderState state) {
        var client=Minecraft.getInstance();
        return state instanceof AvatarRenderState avatar && client.player!=null && avatar.id==client.player.getId()
            && !client.options.getCameraType().isFirstPerson()
            && UnsClient.STATS.flag("hideThirdPerson",false) && UnsClient.STATS.flag("thirdPersonItem",false);
    }

    @Inject(method=UNS_SUBMIT,at=@At("HEAD"))
    private void uns$hideBody(LivingEntityRenderState state,PoseStack pose,SubmitNodeCollector collector,
                              CameraRenderState camera,CallbackInfo ci) {
        if(!uns$handOnly(state)) return;
        state.isInvisible=true;
        state.isInvisibleToPlayer=true;
        state.outlineColor=0;
        state.nameTag=null;
        state.scoreText=null;
        state.displayFireAnimation=false;
        state.shadowRadius=0;
        state.shadowPieces.clear();
    }

    @SuppressWarnings({"rawtypes","unchecked"})
    @Redirect(method=UNS_SUBMIT,at=@At(value="INVOKE",target="Lnet/minecraft/client/renderer/entity/layers/RenderLayer;submit(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;ILnet/minecraft/client/renderer/entity/state/EntityRenderState;FF)V"))
    private void uns$onlyHand(RenderLayer layer,PoseStack pose,SubmitNodeCollector collector,int light,
                              EntityRenderState state,float yRot,float xRot) {
        if(!uns$handOnly(state) || layer instanceof PlayerItemInHandLayer) {
            layer.submit(pose,collector,light,state,yRot,xRot);
        }
    }
}
