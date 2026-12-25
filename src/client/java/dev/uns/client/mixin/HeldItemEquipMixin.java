package dev.uns.client.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.uns.client.HeldItemVisuals;
import net.minecraft.client.player.FirstPersonHandsAndItems;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(FirstPersonHandsAndItems.class)
abstract class HeldItemEquipMixin {
    @Shadow private ItemStack mainHandItem;
    @Shadow private float mainHandHeight;
    @Unique private int uns$visibleSlot = -1;

    // A missed attack resets the swap timer too. Ignore it for an equipped item,
    // leaving vanilla in charge of actual swaps, item use and busy hands.
    @ModifyExpressionValue(method = "tick", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/client/player/LocalPlayer;getItemSwapScale(F)F"))
    private float uns$steadyHand(float scale, LocalPlayer player) {
        if (!HeldItemVisuals.enabled() || mainHandItem.isEmpty() || mainHandItem != player.getMainHandItem()) return scale;
        return mainHandHeight >= 1f || player.isSwinging() ? 1f : scale;
    }

    @ModifyReturnValue(method = "shouldInstantlyReplaceVisibleItem", at = @At("RETURN"))
    private boolean uns$updateHeldStack(boolean vanilla, ItemStack from, ItemStack to, LocalPlayer player) {
        if (vanilla || !HeldItemVisuals.enabled() || !ItemStack.isSameItem(from, to)) return vanilla;
        return to == player.getOffhandItem() || uns$visibleSlot == player.getInventory().getSelectedSlot();
    }

    @Inject(method = "tick", at = @At("TAIL"))
    private void uns$trackVisibleSlot(LocalPlayer player, CallbackInfo ci) {
        // Track the displayed stack, since a hotbar change can take several ticks.
        if (mainHandItem == player.getMainHandItem()) uns$visibleSlot = player.getInventory().getSelectedSlot();
    }
}
