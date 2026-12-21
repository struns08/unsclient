package dev.uns.client.mixin;

import dev.uns.client.UnsClient;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.extract.LevelExtractor;
import net.minecraft.world.entity.Entity;
import net.minecraft.client.renderer.culling.Frustum;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LevelExtractor.class)
abstract class HidePlayerMixin {
    @Inject(method="isEntityVisible",at=@At("HEAD"),cancellable=true)
    private void uns$hide(Entity entity,Frustum frustum,double x,double y,double z,float partial,long fade,
                          CallbackInfoReturnable<Boolean> cir) {
        var client=Minecraft.getInstance();
        if(UnsClient.STATS.flag("hideThirdPerson",false) && !UnsClient.STATS.flag("thirdPersonItem",false) && entity==client.player
            && !client.options.getCameraType().isFirstPerson()) cir.setReturnValue(false);
    }
}
