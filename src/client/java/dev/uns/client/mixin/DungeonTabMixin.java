package dev.uns.client.mixin;

import dev.uns.client.dungeon.DungeonParty;
import net.minecraft.client.gui.components.PlayerTabOverlay;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(PlayerTabOverlay.class)
abstract class DungeonTabMixin {
    @Inject(method="getNameForDisplay",at=@At("RETURN"),cancellable=true)
    private void uns$levels(PlayerInfo info,CallbackInfoReturnable<Component> cir) {
        var name=DungeonParty.level(cir.getReturnValue());
        if(name!=null) cir.setReturnValue(name);
    }
}
