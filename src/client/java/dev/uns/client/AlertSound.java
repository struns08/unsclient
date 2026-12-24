package dev.uns.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvents;

/** Shared volume and sound playback for the Don Expresso and drill fuel alerts. */
final class AlertSound {
    private AlertSound() {}

    static void play(String volumeKey) {
        int maxStep=volumeKey.equals("donExpressoSoundVolume")?36:20;
        float volume=(100+UnsClient.STATS.option(volumeKey,0,maxStep+1)*25)/100f;
        var sound=volumeKey.equals("donExpressoSoundVolume")?SoundEvents.WITHER_HURT:SoundEvents.VILLAGER_NO;
        var manager=Minecraft.getInstance().getSoundManager();
        for(float remaining=volume;remaining>0;remaining-=1f)
            manager.play(SimpleSoundInstance.forUI(sound,1f,Math.min(1f,remaining)));
    }
}
