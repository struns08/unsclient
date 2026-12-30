package dev.uns.client.mixin;

import dev.uns.client.VisualFeatures;
import dev.uns.client.dungeon.DungeonManager;
import dev.uns.client.Diana;
import dev.uns.client.MiningFeatures;
import dev.uns.client.MetalDetectorSolver;
import dev.uns.client.FarmerSafety;
import dev.uns.client.TreasureChestSolver;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundSetActionBarTextPacket;
import net.minecraft.network.protocol.game.ClientboundSystemChatPacket;
import net.minecraft.network.protocol.game.ClientboundLevelParticlesPacket;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Read server values on the client thread before the overlay can be changed or hidden. */
@Mixin(ClientPacketListener.class)
abstract class StatusPacketMixin {
    @Inject(method={"handleMovePlayer", "handleRotatePlayer"}, at=@At("TAIL"))
    private void uns$pauseFarmerOnCorrection(CallbackInfo ci) {
        FarmerSafety.interrupt("Server correction");
    }

    @Inject(method="handleInitializeBorder",at=@At("TAIL"))
    private void uns$border(net.minecraft.network.protocol.game.ClientboundInitializeBorderPacket packet,CallbackInfo ci) {
        DungeonManager.border(packet.getWarningTime());
    }
    @Inject(method="handleParticleEvent",at=@At("HEAD"),cancellable=true)
    private void uns$chestParticle(ClientboundLevelParticlesPacket packet,CallbackInfo ci) {
        if(Minecraft.getInstance().isSameThread()) {
            dev.uns.client.FishingHotspots.particle(packet);
            DungeonManager.particle(packet);
            if(DungeonManager.hideParticles()) {ci.cancel();return;}
            TreasureChestSolver.particle(packet);
            Diana.particle(packet);
        }
    }

    @Inject(method="handleSoundEvent",at=@At("HEAD"),cancellable=true)
    private void uns$chestSound(ClientboundSoundPacket packet,CallbackInfo ci) {
        if(Minecraft.getInstance().isSameThread()) {
            if(dev.uns.client.EtherwarpOverlay.sound(packet)) {ci.cancel();return;}
            if(DungeonManager.sound(packet) || Diana.mute(packet)) {ci.cancel();return;}
            TreasureChestSolver.sound(packet);
            dev.uns.client.QuickFish.onSound(packet);
        }
    }

    @Inject(method="setActionBarText", at=@At("HEAD"))
    private void uns$readStatus(ClientboundSetActionBarTextPacket packet, CallbackInfo ci) {
        if (Minecraft.getInstance().isSameThread()) {
            VisualFeatures.actionBar(packet.text().getString());
            MetalDetectorSolver.actionBar(packet.text().getString());
        }
    }

    @Inject(method="handleSystemChat", at=@At("HEAD"))
    private void uns$readOverlay(ClientboundSystemChatPacket packet, CallbackInfo ci) {
        if (!Minecraft.getInstance().isSameThread()) return;
        if (packet.overlay()) {
            VisualFeatures.actionBar(packet.content().getString());
            MetalDetectorSolver.actionBar(packet.content().getString());
        }
        else {
            dev.uns.client.Slayers.chat(packet.content().getString());
            MiningFeatures.puzzlerChat(packet.content().getString());
            MetalDetectorSolver.chat(packet.content().getString());
        }
    }
}
