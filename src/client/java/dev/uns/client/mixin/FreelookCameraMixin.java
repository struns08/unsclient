package dev.uns.client.mixin;

import dev.uns.client.Freelook;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Camera.class)
abstract class FreelookCameraMixin {
    @Shadow public abstract Entity entity();
    @Shadow protected abstract void setRotation(float yaw,float pitch);
    @Shadow protected abstract void setPosition(Vec3 position);
    @Shadow protected abstract void move(float forward,float up,float right);
    @Shadow private float getMaxZoom(float distance) { throw new AssertionError(); }

    @Inject(method="alignWithEntity",at=@At("TAIL"))
    private void uns$freelook(float partialTicks,CallbackInfo ci) {
        Entity entity=entity();
        if(!Freelook.active() || entity==null || entity!=Minecraft.getInstance().player) return;
        setRotation(Freelook.yaw(),Freelook.pitch());
        setPosition(entity.getEyePosition(partialTicks));
        move(-getMaxZoom(Freelook.distance()),0,0);
    }
}
