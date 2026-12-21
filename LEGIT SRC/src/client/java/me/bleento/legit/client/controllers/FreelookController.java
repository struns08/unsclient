package me.bleento.legit.client.controllers;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.Perspective;
import net.minecraft.util.math.MathHelper;

public class FreelookController {

    public static boolean enabled = false;

    private static double cameraYaw;
    private static double cameraPitch;
    public static boolean firstFrame = true;

    public static double orbitDistance = 4.0;
    public static double targetOrbitDistance = 4.0;

    public static void toggle() {
        MinecraftClient minecraftClient = PlayerController.minecraftClient;
        if (minecraftClient.player == null) return;
        if(!enabled) minecraftClient.options.setPerspective(Perspective.THIRD_PERSON_BACK);
        enabled = !enabled;
        firstFrame = true;
        if(!enabled) minecraftClient.options.setPerspective(Perspective.FIRST_PERSON);
    }
    public static void addRotation(double yawDelta, double pitchDelta) {
        cameraYaw += yawDelta;
        cameraPitch += pitchDelta;
        cameraPitch = MathHelper.clamp(cameraPitch, -90.0F, 90.0F);
    }
    public static double getCameraYaw() {
        return cameraYaw;
    }
    public static double getCameraPitch() {
        return cameraPitch;
    }
}