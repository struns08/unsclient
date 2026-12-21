package dev.uns.client;

import dev.uns.client.mixin.MinecraftAttackAccess;
import net.minecraft.client.Minecraft;
import java.util.concurrent.ThreadLocalRandom;

/** Hold-to-run client action with a fixed timing profile. */
final class AutoClicker {
    private static final double VARIATION=0.10;
    private static long next;
    private static boolean held;

    static void tick(Minecraft client) {
        if(!UnsClient.STATS.autoClickEnabled() || UnsClient.autoClickKey==null
            || !UnsClient.autoClickKey.isDown() || client.player==null
            || client.level==null || client.gui.screen()!=null) {
            held=false;
            return;
        }
        long now=System.nanoTime();
        if(held && now<next) return;
        ((MinecraftAttackAccess)(Object)client).uns$startAttack();
        double factor=1+ThreadLocalRandom.current().nextDouble(-VARIATION,VARIATION);
        long interval=(long)((1_000_000_000L/UnsClient.STATS.clickRate())*factor);
        // Carry normal tick lateness forward so the target rate stays accurate.
        long deadline=held?next+interval:now+interval;
        next=deadline<=now?now+interval:deadline;
        held=true;
    }
}
