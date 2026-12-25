package dev.uns.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;

/** Shared pause rules, action bar and three-hit alarm for the two farmers. */
public final class FarmerSafety {
    private FarmerSafety() {}

    static void status(String text) {
        var player = Minecraft.getInstance().player;
        if (player != null) player.sendOverlayMessage(ChatMessages.message(text));
    }

    static boolean viewChanged(LocalPlayer player, float yaw, float pitch) {
        return Math.abs(Mth.wrapDegrees(player.getYRot() - yaw)) > 2.0F
            || Math.abs(player.getXRot() - pitch) > 2.0F;
    }

    static String interruption(Minecraft client) {
        if (client.player == null || client.level == null || client.getConnection() == null) return "Disconnected";
        if (!client.player.isAlive() || client.player.isSpectator()) return "Player unavailable";
        if (client.gui.screen() != null || client.gui.overlay() != null || client.isPaused()) return "Menu opened";
        if (!client.isWindowActive() && !PictureInPicture.active() && !PictureInPicture.settling()) return "Focus lost";
        if (!client.mouseHandler.isMouseGrabbed()) return "Mouse released";
        return null;
    }

    public static void interrupt(String reason) {
        boolean garden = ProgrammableFarmer.running();
        if (!garden && !RedSandFarmer.running()) return;
        if (garden) ProgrammableFarmer.pause();
        else RedSandFarmer.stop();
        PictureInPicture.interrupt();
        status((garden ? "Paused · Lane " + ProgrammableFarmer.savedLane() : "Mining stopped") + " · " + reason);

        // Five ticks between hits, as in RSM. Scheduling survives the route stopping.
        var sounds = Minecraft.getInstance().getSoundManager();
        sounds.play(SimpleSoundInstance.forUI(SoundEvents.ANVIL_LAND, 1f, 1f));
        sounds.playDelayed(SimpleSoundInstance.forUI(SoundEvents.ANVIL_LAND, 1f, 1f), 5);
        sounds.playDelayed(SimpleSoundInstance.forUI(SoundEvents.ANVIL_LAND, 1f, 1f), 10);
    }
}
