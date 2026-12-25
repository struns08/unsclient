package dev.uns.client;

import java.util.Random;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;

final class RedSandAim {

    private static final Minecraft minecraftClient = Minecraft.getInstance();

    private RedSandAim() {
    }

    private static LocalPlayer getPlayer() {
        return minecraftClient.player;
    }

    // Ostatak posle zaokruzivanja, prenosi se u sledeci frame
    private static double restYaw, restPitch;

    private static final Random pitchRandom = new Random();
    private static double pitchFrom, pitchTo, sweepDegrees, turnedDegrees;

    static void resetTurnRemainders() {
        restYaw = restPitch = 0;
        pitchFrom = 0;
        beginSweep(pitchRandom.nextBoolean() ? 1 : -1);
    }

    private static void beginSweep(int direction) {
        // Menjamo amplitudu i nagib samo na prelazu, bez suma po frejmu.
        pitchTo = direction * pitchRandom.nextDouble(0.65, 0.95);
        sweepDegrees = Math.abs(pitchTo - pitchFrom) / pitchRandom.nextDouble(0.014, 0.018);
        turnedDegrees = 0;
    }

    // Linearna veza na sredini, sa kratkim usporavanjem na oba kraja.
    private static double pitchOffset() {
        double t = turnedDegrees / sweepDegrees;
        double edge = 0.1;
        double progress;
        if (t < edge) progress = t * t / (2 * edge);
        else if (t > 1 - edge) progress = 1 - edge - (1 - t) * (1 - t) / (2 * edge);
        else progress = t - edge / 2;
        return pitchFrom + (pitchTo - pitchFrom) * progress / (1 - edge);
    }

    private static double mouseStep() {
        double f = minecraftClient.options.sensitivity().get() * 0.6 + 0.2;
        return f * f * f * 1.2;
    }

    private static long yawCounts(double degrees, double step) {
        restYaw += degrees / step;
        long counts = Math.round(restYaw);
        restYaw -= counts;
        return counts;
    }

    /** Vraca pomeraj nagiba pre zaokruzivanja na korake misa. */
    static double turnAlongRoute(double yawDegrees, float basePitch) {
        LocalPlayer player = getPlayer();
        if (player == null) return 0;
        double step = mouseStep();
        long countsX = yawCounts(yawDegrees, step);
        if (countsX == 0) return 0;

        double pitch = Mth.clamp(basePitch + pitchOffset(), -90.0, 90.0);
        double remaining = Math.abs(countsX * step);
        while (turnedDegrees + remaining >= sweepDegrees) {
            remaining -= sweepDegrees - turnedDegrees;
            pitchFrom = pitchTo;
            beginSweep(pitchFrom > 0 ? -1 : 1);
        }
        turnedDegrees += remaining;
        double nextPitch = Mth.clamp(basePitch + pitchOffset(), -90.0, 90.0);
        applyTurn(player, countsX, nextPitch - pitch, step);
        return nextPitch - pitch;
    }

    /** Okrece kameru u koracima misa, isto kao vanilla MouseHandler. */
    public static void turn(double yawDegrees, double pitchDegrees) {
        LocalPlayer player = getPlayer();
        if (player == null) return;
        double step = mouseStep();
        applyTurn(player, yawCounts(yawDegrees, step), pitchDegrees, step);
    }

    private static void applyTurn(LocalPlayer player, long countsX, double pitchDegrees, double degreesPerCount) {
        restPitch += pitchDegrees / degreesPerCount;
        // Histereza sprecava naizmenicne korake na granici zaokruzivanja.
        long countsY = Math.abs(restPitch) < 0.65 ? 0 : Math.round(restPitch);
        restPitch -= countsY;

        // Entity.turn mnozi ulaz sa 0.15
        player.turn(countsX * degreesPerCount / 0.15, countsY * degreesPerCount / 0.15);
    }

    public static float getYaw() {
        LocalPlayer player = getPlayer();
        return player != null ? player.getYRot() : 0.0F;
    }

    public static float getPitch() {
        LocalPlayer player = getPlayer();
        return player != null ? player.getXRot() : 0.0F;
    }
}
