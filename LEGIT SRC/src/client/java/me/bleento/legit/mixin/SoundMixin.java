package me.bleento.legit.mixin;

import me.bleento.legit.client.controllers.FishingController;
import net.minecraft.client.network.ClientPlayNetworkHandler;
import net.minecraft.network.packet.s2c.play.PlaySoundS2CPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientPlayNetworkHandler.class)
public class SoundMixin {
    //Activates whenever a sound is played
    @Inject(method = "onPlaySound", at = @At("HEAD"))
    private void onPlaySound(PlaySoundS2CPacket packet, CallbackInfo ci) {
        if (packet.getSound() != null && packet.getSound().value() != null) {
            String soundId = packet.getSound().value().toString();
            FishingController.onSound(soundId);
        }
    }
}
