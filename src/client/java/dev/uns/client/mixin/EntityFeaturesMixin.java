package dev.uns.client.mixin;

import dev.uns.client.EntityGlow;
import dev.uns.client.Slayers;
import dev.uns.client.Freelook;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Entity.class)
abstract class EntityFeaturesMixin {
    @Inject(method="isCurrentlyGlowing",at=@At("HEAD"),cancellable=true)
    private void uns$glow(CallbackInfoReturnable<Boolean> cir) {
        Entity entity=(Entity)(Object)this;
        if(dev.uns.client.PlayerGlow.matches(entity)) {cir.setReturnValue(true);return;}
        int color=Slayers.glowColor(entity);
        if((color!=0 && EntityGlow.visibleToCamera(entity)) || EntityGlow.matches(entity)) cir.setReturnValue(true);
    }
    @Inject(method="getTeamColor",at=@At("HEAD"),cancellable=true)
    private void uns$glowColor(CallbackInfoReturnable<Integer> cir) {
        Entity entity=(Entity)(Object)this;
        if(dev.uns.client.PlayerGlow.matches(entity)) {cir.setReturnValue(dev.uns.client.PlayerGlow.color(entity));return;}
        int color=Slayers.glowColor(entity);
        if(color!=0 && EntityGlow.visibleToCamera(entity)) cir.setReturnValue(color);
        else if(EntityGlow.matches(entity)) cir.setReturnValue(EntityGlow.color());
    }
    @Inject(method="turn",at=@At("HEAD"),cancellable=true)
    private void uns$freelook(double yaw,double pitch,CallbackInfo ci) {
        if((Object)this instanceof LocalPlayer && (Object)this==Minecraft.getInstance().player && Freelook.active()) {
            Freelook.turn(yaw,pitch);
            ci.cancel();
        }
    }
}
