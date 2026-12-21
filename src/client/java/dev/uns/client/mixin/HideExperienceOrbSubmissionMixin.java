package dev.uns.client.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.uns.client.UnsClient;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.ExperienceOrbRenderer;
import net.minecraft.client.renderer.entity.state.ExperienceOrbRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Final render-state guard for close orbs which bypass normal visibility culling. */
@Mixin(ExperienceOrbRenderer.class)
abstract class HideExperienceOrbSubmissionMixin {
    @Inject(method="submit",at=@At("HEAD"),cancellable=true)
    private void uns$hideSubmittedExperienceOrbs(ExperienceOrbRenderState state,PoseStack poseStack,
        SubmitNodeCollector collector,CameraRenderState camera,CallbackInfo ci) {
        if(UnsClient.STATS.flag("hideXpBalls",false)) ci.cancel();
    }
}
