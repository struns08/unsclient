package dev.uns.client.mixin;

import com.mojang.blaze3d.platform.InputConstants;
import dev.uns.client.ChatWaypoints;
import net.minecraft.client.Minecraft;
import net.minecraft.client.MouseHandler;
import net.minecraft.client.input.MouseButtonInfo;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value=MouseHandler.class,priority=1300)
abstract class ChatWaypointMouseMixin {
    @Unique private boolean uns$waypointClick;
    @Inject(method="onButton",at=@At("HEAD"),cancellable=true)
    private void uns$dismissWaypoint(long window,MouseButtonInfo button,int action,CallbackInfo ci) {
        var mc=Minecraft.getInstance();if(window!=mc.getWindow().handle() || button.button()!=InputConstants.MOUSE_BUTTON_LEFT) return;
        if(uns$waypointClick) {
            if(action==InputConstants.RELEASE) uns$waypointClick=false;
            mc.options.keyAttack.setDown(false);while(mc.options.keyAttack.consumeClick()) {}ci.cancel();return;
        }
        if(action!=InputConstants.PRESS || mc.gui.overlay()!=null
            || !(InputConstants.isKeyDown(InputConstants.KEY_LSHIFT) || InputConstants.isKeyDown(InputConstants.KEY_RSHIFT))) return;
        double x=mc.mouseHandler.isMouseGrabbed()?mc.getWindow().getGuiScaledWidth()/2d:mc.mouseHandler.getScaledXPos(mc.getWindow());
        double y=mc.mouseHandler.isMouseGrabbed()?mc.getWindow().getGuiScaledHeight()/2d:mc.mouseHandler.getScaledYPos(mc.getWindow());
        if(ChatWaypoints.dismissAt(x,y)) {uns$waypointClick=true;mc.options.keyAttack.setDown(false);while(mc.options.keyAttack.consumeClick()) {}ci.cancel();}
    }
}
