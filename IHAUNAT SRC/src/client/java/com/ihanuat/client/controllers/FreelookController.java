package com.ihanuat.client.controllers;

import net.minecraft.client.CameraType;
import net.minecraft.util.Mth;

public class FreelookController {

    public static boolean enabled = false;

    private static double cameraYaw;
    private static double cameraPitch;
    public static boolean firstFrame = true;

    public static double orbitDistance = 4.0;
    public static double targetOrbitDistance = 4.0;

    public static void toggle() {

        if (PlayerController.minecraftClient.player == null) return;

        if (!enabled)
            PlayerController.minecraftClient.options.setCameraType(CameraType.THIRD_PERSON_BACK);

        enabled = !enabled;
        firstFrame = true;

        if (!enabled)
            PlayerController.minecraftClient.options.setCameraType(CameraType.FIRST_PERSON);
    }

    public static void addRotation(double yawDelta, double pitchDelta) {
        cameraYaw += yawDelta;
        cameraPitch += pitchDelta;
        cameraPitch = Mth.clamp(cameraPitch, -90.0, 90.0);
    }

    public static double getCameraYaw() {
        return cameraYaw;
    }

    public static double getCameraPitch() {
        return cameraPitch;
    }
}
