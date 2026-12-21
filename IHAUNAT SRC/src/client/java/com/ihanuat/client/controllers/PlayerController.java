package com.ihanuat.client.controllers;

import net.minecraft.client.Minecraft;

public final class PlayerController {
    public static final Minecraft minecraftClient = Minecraft.getInstance();
    
    public static void moveForward(boolean enabled) {
        minecraftClient.options.keyUp.setDown(enabled);
    }
    public static void sprint(boolean enabled) {
        minecraftClient.options.keySprint.setDown(enabled);
    }
    public static void moveBackwards(boolean enabled) {
        minecraftClient.options.keyDown.setDown(enabled);
    }
    public static void moveLeft(boolean enabled) {
        minecraftClient.options.keyLeft.setDown(enabled);
    }
    public static void moveRight(boolean enabled) {
        minecraftClient.options.keyRight.setDown(enabled);
    }
    public static void jump() {
        minecraftClient.options.keyJump.setDown(true);
        minecraftClient.options.keyJump.setDown(false);
    }
    public static void jumpHold(boolean enabled) {
        minecraftClient.options.keyJump.setDown(enabled);
    }
    public static void sneak(boolean enabled) {
        minecraftClient.options.keyShift.setDown(enabled);
    }
    public static void stopMovement() {
        minecraftClient.options.keyUp.setDown(false);
        minecraftClient.options.keyDown.setDown(false);
        minecraftClient.options.keyLeft.setDown(false);
        minecraftClient.options.keyRight.setDown(false);
        minecraftClient.options.keyJump.setDown(false);
        minecraftClient.options.keyShift.setDown(false);
        minecraftClient.options.keySprint.setDown(false);
    }
    public static void stopAllInput() {
        minecraftClient.options.keyUp.setDown(false);
        minecraftClient.options.keyDown.setDown(false);
        minecraftClient.options.keyLeft.setDown(false);
        minecraftClient.options.keyRight.setDown(false);
        minecraftClient.options.keyJump.setDown(false);
        minecraftClient.options.keyShift.setDown(false);
        minecraftClient.options.keySprint.setDown(false);
        minecraftClient.options.keyAttack.setDown(false);
        minecraftClient.options.keyUse.setDown(false);
    }
    public static void attack(boolean enabled) {
        minecraftClient.options.keyAttack.setDown(enabled);
    }
    public static void use(boolean enabled) {
        minecraftClient.options.keyUse.setDown(enabled);
    }
}