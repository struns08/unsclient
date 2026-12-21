package com.ihanuat.client.mixin;

import com.ihanuat.client.controllers.*;
import net.minecraft.client.DeltaTracker;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(net.minecraft.client.Camera.class)
public abstract class CameraMixin {

    @Unique
    private double prevCameraX, prevCameraY, prevCameraZ;

    @Shadow
    protected abstract void setRotation(float yaw, float pitch);

    @Shadow
    protected abstract void setPosition(double x, double y, double z);

    @Shadow
    public abstract Entity entity();

    @Inject(method = "update", at = @At("TAIL"))
    private void onUpdate(DeltaTracker deltaTracker, CallbackInfo ci) {
        if (!FreelookController.enabled) return;

        Entity entity = this.entity();
        if (entity == null) return;

        float yaw = (float) FreelookController.getCameraYaw();
        float pitch = (float) FreelookController.getCameraPitch();

        this.setRotation(yaw, pitch);

        Vec3 forward = Vec3.directionFromRotation(new Vec2(pitch, yaw));
        Vec3 offset = forward.scale(-FreelookController.orbitDistance);

        float partialTick = deltaTracker.getGameTimeDeltaPartialTick(true);
        Vec3 interpolatedPos = entity.getPosition(partialTick);

        Vec3 targetPos = new Vec3(
                interpolatedPos.x + offset.x,
                interpolatedPos.y + entity.getEyeHeight(Pose.STANDING) + offset.y,
                interpolatedPos.z + offset.z
        );

        if (FreelookController.firstFrame) {
            this.setPosition(targetPos.x, targetPos.y, targetPos.z);

            prevCameraX = targetPos.x;
            prevCameraY = targetPos.y;
            prevCameraZ = targetPos.z;

            FreelookController.firstFrame = false;
        } else {
            double newX = prevCameraX + targetPos.x - prevCameraX;
            double newY = prevCameraY + targetPos.y - prevCameraY;
            double newZ = prevCameraZ + targetPos.z - prevCameraZ;
            FreelookController.orbitDistance += FreelookController.targetOrbitDistance - FreelookController.orbitDistance;

            this.setPosition(newX, newY, newZ);

            prevCameraX = newX;
            prevCameraY = newY;
            prevCameraZ = newZ;
        }
    }
}