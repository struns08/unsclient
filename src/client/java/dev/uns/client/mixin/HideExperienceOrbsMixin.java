package dev.uns.client.mixin;

import dev.uns.client.UnsClient;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ExperienceOrb;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Skips client rendering for XP orbs while leaving pickup and XP mechanics alone. */
@Mixin(EntityRenderer.class)
abstract class HideExperienceOrbsMixin {
    @Inject(method="shouldRender",at=@At("HEAD"),cancellable=true)
    private void uns$hideExperienceOrbs(Entity entity,Frustum frustum,double x,double y,double z,float partialTick,
        CallbackInfoReturnable<Boolean> cir) {
        if(dev.uns.client.dungeon.DungeonManager.hidden(entity) || entity instanceof ExperienceOrb && UnsClient.STATS.flag("hideXpBalls",false)) cir.setReturnValue(false);
    }
}
