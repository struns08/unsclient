package dev.uns.client.mixin;

import dev.uns.client.Slayers;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.SoundEngine;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(SoundEngine.class)
abstract class SlayerSoundMixin {
    @Inject(method="play",at=@At("HEAD"),cancellable=true)
    private void uns$filterSound(SoundInstance sound,CallbackInfoReturnable<SoundEngine.PlayResult> cir) {
        if(!Slayers.allowSound(sound)) cir.setReturnValue(SoundEngine.PlayResult.NOT_STARTED);
    }
}
