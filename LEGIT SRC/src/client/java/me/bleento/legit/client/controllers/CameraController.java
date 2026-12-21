package me.bleento.legit.client.controllers;

import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderEvents;
import net.minecraft.client.MinecraftClient;


public class CameraController {

    private static double startYaw;
    private static double startPitch;
    private static double targetYaw;
    private static double targetPitch;
    private static long startTime;
    private static long duration;
    private static boolean looking = false;

    private CameraController() {
        WorldRenderEvents.BEFORE_ENTITIES.register(context -> tick());
    }
    private void tick() {
        if (!looking || PlayerController.minecraftClient.player == null) return;

        long elapsed = System.currentTimeMillis() - startTime;
        double t = Math.min(1f, elapsed / duration);

        double smooth = (10 * Math.pow(t, 3) - 15 * Math.pow(t, 4) + 6 * Math.pow(t, 5));

        double yaw = startYaw + (targetYaw - startYaw) * smooth;
        double pitch = startPitch + (targetPitch - startPitch) * smooth;

        PlayerController.minecraftClient.player.setYaw((float) yaw);
        PlayerController.minecraftClient.player.setPitch((float) pitch);

        if (t >= 1f) {
            looking = false;
            PlayerController.minecraftClient.player.setYaw((float) targetYaw);
            PlayerController.minecraftClient.player.setPitch((float) targetPitch);
        }
    }
    public static void smoothLook(double newYaw, double newPitch) {
        MinecraftClient client = MinecraftClient.getInstance();
        startYaw = client.player.getYaw();
        startPitch = client.player.getPitch();
        targetYaw = newYaw;
        targetPitch = newPitch;

        float dYaw = Math.abs((float) (startYaw - targetYaw));
        float dPitch = Math.abs((float) (startPitch - targetPitch));

        duration = (long) ((dYaw + dPitch) * 2.5f); // 2.5 is speed of rotation
        if (duration < 40) duration = 40;

        startTime = System.currentTimeMillis();
        looking = true;
    }
    public void setYaw(double yaw) {
        PlayerController.minecraftClient.player.setYaw((float) yaw);

    }
    public void setPitch(double pitch) {
        PlayerController.minecraftClient.player.setPitch((float) pitch);
    }
    public static void setRotation(double yaw, double pitch) {
        PlayerController.minecraftClient.player.setYaw((float) yaw);
        PlayerController.minecraftClient.player.setPitch((float) pitch);
    }
}