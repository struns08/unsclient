package dev.uns.client.mixin;

import dev.uns.client.UnsClient;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Entity.class)
abstract class PlayerFireMixin {
    @Inject(method="displayFireAnimation",at=@At("HEAD"),cancellable=true)
    private void uns$hidePlayerFire(CallbackInfoReturnable<Boolean> cir) {
        if((Object)this instanceof Player && UnsClient.STATS.flag("hidePlayerFire",false)) cir.setReturnValue(false);
    }
}
