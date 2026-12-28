package dev.uns.client.mixin;

import dev.uns.client.dungeon.DungeonManager;
import net.minecraft.client.multiplayer.ClientCommonPacketListenerImpl;
import net.minecraft.network.protocol.common.ClientboundPingPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientCommonPacketListenerImpl.class)
abstract class DungeonClockMixin {
    @Inject(method="handlePing",at=@At("TAIL"))
    private void uns$serverTick(ClientboundPingPacket packet,CallbackInfo ci) {
        DungeonManager.serverTick(packet.getId());
        dev.uns.client.kuudra.KuudraRuntime.serverTick(packet.getId());
    }
}
