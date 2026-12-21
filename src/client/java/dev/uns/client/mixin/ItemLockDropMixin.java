package dev.uns.client.mixin;

import dev.uns.client.ItemLock;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(MultiPlayerGameMode.class)
abstract class ItemLockDropMixin {
    @Inject(method="dropItem",at=@At("HEAD"),cancellable=true)
    private void uns$blockLockedHotbarDrop(LocalPlayer player,boolean all,CallbackInfo ci) {
        if(ItemLock.isProtected(player.getMainHandItem())) ci.cancel();
    }
}
