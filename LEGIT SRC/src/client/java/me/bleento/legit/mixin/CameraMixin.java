package me.bleento.legit.mixin;

import me.bleento.legit.client.controllers.FreelookController;
import net.minecraft.util.math.Vec3d;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(net.minecraft.client.render.Camera.class)
public abstract class CameraMixin {

    @Unique
    private double prevCameraX, prevCameraY, prevCameraZ;

    @Shadow
    protected abstract void setRotation(float yaw, float pitch);

    @Shadow
    protected abstract void setPos(double x, double y, double z);

    @Inject(method = "update", at = @At("TAIL"))
    private void onUpdate(
            net.minecraft.world.BlockView world,
            net.minecraft.entity.Entity entity,
            boolean thirdPerson,
            boolean inverseView,
            float tickDelta,
            CallbackInfo ci)
    {
        if (!FreelookController.enabled) return;

        float yaw = (float) FreelookController.getCameraYaw();
        float pitch = (float) FreelookController.getCameraPitch();

        this.setRotation(yaw, pitch);

        Vec3d forward = Vec3d.fromPolar(pitch, yaw);
        Vec3d offset = forward.multiply(-FreelookController.orbitDistance);

        Vec3d targetPos = new Vec3d(entity.getX() + offset.x, entity.getY() + entity.getStandingEyeHeight() + offset.y, entity.getZ() + offset.z);

        if (FreelookController.firstFrame) {
            this.setPos(targetPos.x, targetPos.y, targetPos.z);

            prevCameraX = targetPos.x;
            prevCameraY = targetPos.y;
            prevCameraZ = targetPos.z;

            FreelookController.firstFrame = false;
        }
        else {
            double lerpFactor = 0.15;
            double newX = prevCameraX + (targetPos.x - prevCameraX) * lerpFactor;
            double newY = prevCameraY + (targetPos.y - prevCameraY) * lerpFactor;
            double newZ = prevCameraZ + (targetPos.z - prevCameraZ) * lerpFactor;
            FreelookController.orbitDistance += (FreelookController.targetOrbitDistance - FreelookController.orbitDistance) * lerpFactor;

            this.setPos(newX, newY, newZ);

            prevCameraX = newX;
            prevCameraY = newY;
            prevCameraZ = newZ;
        }
    }
}

