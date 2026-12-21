package dev.uns.client.mixin;

import dev.uns.client.AbilityCooldownHud;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemCooldowns;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ItemCooldowns.class)
abstract class ItemCooldownsMixin {
    @Inject(method="onCooldownStarted",at=@At("HEAD"))
    private void uns$cooldownStarted(Identifier group,int ticks,CallbackInfo ci) {
        AbilityCooldownHud.cooldownStarted((ItemCooldowns)(Object)this,group,ticks);
    }

    @Inject(method="onCooldownEnded",at=@At("HEAD"))
    private void uns$cooldownEnded(Identifier group,CallbackInfo ci) {
        AbilityCooldownHud.cooldownEnded((ItemCooldowns)(Object)this,group);
    }
}
