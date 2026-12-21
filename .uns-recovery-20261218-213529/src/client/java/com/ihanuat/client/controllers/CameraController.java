package com.ihanuat.client.controllers;

public class CameraController {

    public static void setYaw(double yaw) {
        PlayerController.minecraftClient.player.setYRot((float) yaw);
    }

    public static void setPitch(double pitch) {
        PlayerController.minecraftClient.player.setXRot((float) pitch);
    }

    public static void setRotation(double yaw, double pitch) {
        PlayerController.minecraftClient.player.setYRot((float) yaw);
        PlayerController.minecraftClient.player.setXRot((float) pitch);
    }
}