package dev.uns.client.mixin;

import dev.uns.client.TooltipScroll;
import net.minecraft.client.Minecraft;
import net.minecraft.client.MouseHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(MouseHandler.class)
abstract class TooltipMouseMixin {
    @Inject(method="onScroll",at=@At("HEAD"),cancellable=true)
    private void uns$scrollTooltip(long handle,double x,double y,CallbackInfo ci) {
        var client=Minecraft.getInstance();
        if(handle!=0 && handle==client.getWindow().handle() && client.gui.overlay()==null &&
            client.gui.screen()!=null && TooltipScroll.scroll(client.gui.screen(),y)) ci.cancel();
    }
}
