package dev.uns.client.mixin;

import dev.uns.client.CommissionMarkers;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundPlayerInfoUpdatePacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientPacketListener.class)
abstract class CommissionTabMixin {
    @Inject(method="handlePlayerInfoUpdate",at=@At("TAIL"))
    private void uns$updateCommissions(ClientboundPlayerInfoUpdatePacket packet,CallbackInfo ci) {
        CommissionMarkers.tick(Minecraft.getInstance());
    }
}
