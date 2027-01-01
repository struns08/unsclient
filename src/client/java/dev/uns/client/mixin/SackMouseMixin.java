package dev.uns.client.mixin;

import dev.uns.client.SackValueHud;
import net.minecraft.client.Minecraft;
import net.minecraft.client.MouseHandler;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value=MouseHandler.class,priority=1200)
abstract class SackMouseMixin {
    @Unique private boolean uns$chestClickHeld;
    @Unique private static void uns$stopAttack(Minecraft client) {
        client.options.keyAttack.setDown(false);
        while(client.options.keyAttack.consumeClick()) {}
    }
    @Inject(method="onButton",at=@At("HEAD"),cancellable=true)
    private void uns$sackClick(long window,MouseButtonInfo button,int action,CallbackInfo ci) {
        var client=Minecraft.getInstance();
        if(window!=client.getWindow().handle()) return;
        if(button.button()==com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT && uns$chestClickHeld) {
            // Finish the consumed gesture, even if the right-click opened a menu.
            if(action==com.mojang.blaze3d.platform.InputConstants.RELEASE) uns$chestClickHeld=false;
            uns$stopAttack(client);
            ci.cancel();return;
        }
        if(client.gui.overlay()!=null) return;
        if(action==com.mojang.blaze3d.platform.InputConstants.PRESS && client.mouseHandler.isMouseGrabbed()
                && (button.button()==com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT
                    || button.button()==com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_RIGHT))
            dev.uns.client.TreasureChestSolver.chestClicked();
        if(action==com.mojang.blaze3d.platform.InputConstants.PRESS
                && button.button()==com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT
                && client.mouseHandler.isMouseGrabbed() && dev.uns.client.TreasureChestSolver.remapChestClick()) {
            uns$chestClickHeld=true;
            uns$stopAttack(client);
            ci.cancel();return;
        }
        var mouse=(MouseHandler)(Object)this;
        var event=new MouseButtonEvent(mouse.getScaledXPos(client.getWindow()),mouse.getScaledYPos(client.getWindow()),button);
        if(dev.uns.client.StorageRenamer.mouseButton(client.gui.screen(),event,action)
            || dev.uns.client.InventorySearch.mouseButton(client.gui.screen(),event,action)
            || SackValueHud.mouseButton(client.gui.screen(),event,action)
            || dev.uns.client.dungeon.DungeonMenus.mouseButton(client.gui.screen(),event,action)) ci.cancel();
    }
}
