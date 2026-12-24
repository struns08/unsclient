package dev.uns.client.mixin;

import dev.uns.client.Freelook;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Camera.class)
abstract class FreelookCameraMixin {
    @Shadow private boolean detached;
    @Shadow protected abstract void setRotation(float yaw,float pitch);
    @Shadow protected abstract void setPosition(Vec3 position);

    @Inject(method="alignWithEntity",at=@At("HEAD"),cancellable=true)
    private void uns$freelook(float partialTicks,CallbackInfo ci) {
        if(!Freelook.controlsView()) return;
        var client=Minecraft.getInstance();
        if((Object)this!=client.gameRenderer.mainCamera()) return;
        // Skip vanilla player alignment and its third-person block collision check.
        detached=true;
        setRotation(Freelook.yaw(),Freelook.pitch());
        // Ihanuat's standing-height pivot keeps the orbit steady when the player crouches.
        var player=client.player;
        Vec3 pivot=player.getPosition(partialTicks).add(0,player.getEyeHeight(Pose.STANDING),0);
        setPosition(Freelook.orbitPosition(pivot));
        ci.cancel();
    }
}
