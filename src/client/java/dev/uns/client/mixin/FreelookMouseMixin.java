package dev.uns.client.mixin;

import dev.uns.client.Freelook;
import net.minecraft.client.Minecraft;
import net.minecraft.client.MouseHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(MouseHandler.class)
abstract class FreelookMouseMixin {
    @Inject(method="onScroll",at=@At("HEAD"),cancellable=true)
    private void uns$distance(long window,double horizontal,double vertical,CallbackInfo ci) {
        var client=Minecraft.getInstance();
        if(dev.uns.client.Zoom.active() && window==client.getWindow().handle() && vertical!=0) {
            dev.uns.client.Zoom.scroll(vertical);ci.cancel();return;
        }
        if(Freelook.active() && client.gui.screen()==null && window==client.getWindow().handle() && vertical!=0) {
            Freelook.scroll(vertical);ci.cancel();
        }
    }
}
