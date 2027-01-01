// Adapted from NoFrills ItemInHandRendererMixin (GPL-3.0), split into the 26.3 hand-state class.
package dev.uns.client.mixin;

import dev.uns.client.Viewmodel;
import net.minecraft.client.player.FirstPersonHandsAndItems;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(FirstPersonHandsAndItems.class)
abstract class ViewmodelEquipMixin {
    @Shadow private float mainHandHeight;
    @Shadow private float offHandHeight;
    @Shadow private float oMainHandHeight;
    @Shadow private float oOffHandHeight;
    @Inject(method="shouldInstantlyReplaceVisibleItem",at=@At("HEAD"),cancellable=true)
    private void uns$instant(ItemStack from,ItemStack to,LocalPlayer player,CallbackInfoReturnable<Boolean> cir) {
        if(Viewmodel.enabled()&&Viewmodel.noEquip.value())cir.setReturnValue(true);
    }
    @Inject(method="tick",at=@At("TAIL"))
    private void uns$height(LocalPlayer player,CallbackInfo ci) {
        if(Viewmodel.enabled()&&Viewmodel.noEquip.value())mainHandHeight=offHandHeight=oMainHandHeight=oOffHandHeight=1f;
    }
}
