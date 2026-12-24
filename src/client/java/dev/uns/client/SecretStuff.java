package dev.uns.client;

import java.util.concurrent.ThreadLocalRandom;
import java.util.regex.Pattern;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;

/** Random bundled audio on server-confirmed mining ability use. */
final class SecretStuff {
    private static final Pattern USED=Pattern.compile("^You used your .+ Pickaxe Ability!$",Pattern.CASE_INSENSITIVE);
    private static final SoundEvent[] SOUNDS=new SoundEvent[5];
    private static long lastPlayed;
    static {
        for(int i=0;i<SOUNDS.length;i++) SOUNDS[i]=SoundEvent.createVariableRangeEvent(
            Identifier.fromNamespaceAndPath("uns","secret_stuff.salute_"+i));
    }
    static void chat(String raw) {
        var client=Minecraft.getInstance();
        if(!UnsClient.STATS.flag("secretStuff",false) || client.player==null || !SkyblockContext.onSkyblock(client)
                || ActualGameChat.isPlayerMessage(raw)) return;
        if(!USED.matcher(SackValues.clean(raw)).matches()) return;
        long now=System.currentTimeMillis();
        if(now-lastPlayed<300) return;
        lastPlayed=now;
        float volume=UnsClient.STATS.option("secretStuffVolume",100,501)/100f;
        SoundEvent sound=SOUNDS[ThreadLocalRandom.current().nextInt(SOUNDS.length)];
        // Minecraft caps each UI sound at 100%; layer the same clip for higher settings.
        for(float remaining=volume;remaining>0;remaining-=1f)
            client.getSoundManager().play(SimpleSoundInstance.forUI(sound,1f,Math.min(1f,remaining)));
    }
    private SecretStuff() {}
}
