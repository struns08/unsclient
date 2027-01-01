package dev.uns.client.mixin;

import dev.uns.client.dungeon.DungeonMenus;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ContainerScreen.class)
abstract class LeapBackgroundMixin {
    @Inject(method="extractBackground",at=@At("HEAD"),cancellable=true)
    private void uns$largeLeapBackground(GuiGraphicsExtractor g,int x,int y,float delta,CallbackInfo ci) {
        if(DungeonMenus.largeLeap((ContainerScreen)(Object)this))ci.cancel();
    }
}
