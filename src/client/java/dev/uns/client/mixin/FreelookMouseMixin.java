package dev.uns.client.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.uns.client.Freelook;
import net.minecraft.client.Minecraft;
import net.minecraft.client.MouseHandler;
import net.minecraft.client.player.LocalPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(MouseHandler.class)
abstract class FreelookMouseMixin {
    // Route only vanilla's processed mouse deltas. Other callers can still turn the player.
    @WrapOperation(method="turnPlayer",at=@At(value="INVOKE",
        target="Lnet/minecraft/client/player/LocalPlayer;turn(DD)V"))
    private void uns$mouseLook(LocalPlayer player,double dx,double dy,Operation<Void> original) {
        if(dev.uns.client.MouseLock.active()) return;
        if(Freelook.controlsView()) Freelook.turn(dx,dy);
        else original.call(player,dx,dy);
    }

    @Inject(method="onScroll",at=@At("HEAD"),cancellable=true)
    private void uns$distance(long window,double horizontal,double vertical,CallbackInfo ci) {
        var client=Minecraft.getInstance();
        if(dev.uns.client.Zoom.active() && window==client.getWindow().handle() && vertical!=0) {
            dev.uns.client.Zoom.scroll(vertical);ci.cancel();return;
        }
        if(Freelook.controlsView() && client.gui.screen()==null && window==client.getWindow().handle() && vertical!=0) {
            Freelook.scroll(vertical);ci.cancel();
        }
    }
}
