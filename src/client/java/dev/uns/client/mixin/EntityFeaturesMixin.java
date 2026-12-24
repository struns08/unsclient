package dev.uns.client.mixin;

import dev.uns.client.EntityGlow;
import dev.uns.client.Slayers;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Entity.class)
abstract class EntityFeaturesMixin {
    @Inject(method="isCurrentlyGlowing",at=@At("HEAD"),cancellable=true)
    private void uns$glow(CallbackInfoReturnable<Boolean> cir) {
        Entity entity=(Entity)(Object)this;
        if(dev.uns.client.PlayerGlow.matches(entity)) {cir.setReturnValue(true);return;}
        // Render Chest routes already-glowing mobs back to the through-wall vanilla pass.
        if(EntityGlow.shouldOutline(entity)) {cir.setReturnValue(false);return;}
        if(Slayers.glowColor(entity)!=0 && EntityGlow.visibleToCamera(entity)) cir.setReturnValue(true);
    }
    @Inject(method="getTeamColor",at=@At("HEAD"),cancellable=true)
    private void uns$glowColor(CallbackInfoReturnable<Integer> cir) {
        Entity entity=(Entity)(Object)this;
        if(dev.uns.client.PlayerGlow.matches(entity)) {cir.setReturnValue(dev.uns.client.PlayerGlow.color(entity));return;}
        int color=Slayers.glowColor(entity);
        if(color!=0 && EntityGlow.visibleToCamera(entity)) cir.setReturnValue(color);
    }
}
