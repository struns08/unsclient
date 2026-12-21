package dev.uns.client.mixin;

import dev.uns.client.SackValueHud;
import net.minecraft.client.Minecraft;
import net.minecraft.client.MouseHandler;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value=MouseHandler.class,priority=1200)
abstract class SackMouseMixin {
    @Inject(method="onButton",at=@At("HEAD"),cancellable=true)
    private void uns$sackClick(long window,MouseButtonInfo button,int action,CallbackInfo ci) {
        var client=Minecraft.getInstance();
        if(window!=client.getWindow().handle() || client.gui.overlay()!=null) return;
        var mouse=(MouseHandler)(Object)this;
        var event=new MouseButtonEvent(mouse.getScaledXPos(client.getWindow()),mouse.getScaledYPos(client.getWindow()),button);
        if(SackValueHud.mouseButton(client.gui.screen(),event,action)) ci.cancel();
    }
}
