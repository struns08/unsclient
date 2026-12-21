package com.ihanuat.client.keybinds;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.resources.Identifier;
import org.lwjgl.glfw.GLFW;

public class Keybinds {
    public static final Keybinds INSTANCE = new Keybinds();

    public static KeyMapping OPEN_GUI;
    public static KeyMapping FREELOOK;
    public static KeyMapping AUTO_ATTACKER;
    public static KeyMapping TESTING_KEYBIND;

    public static final KeyMapping.Category CATEGORY = KeyMapping.Category.register(
            Identifier.fromNamespaceAndPath("ihanuat", "keybinds")
    );

    public static void init() {
        OPEN_GUI = KeyMappingHelper.registerKeyMapping(
            new KeyMapping("Open GUI Key", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_RIGHT_SHIFT, CATEGORY)
        );
        FREELOOK = KeyMappingHelper.registerKeyMapping(
            new KeyMapping("Toggle freelook", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_GRAVE_ACCENT, CATEGORY)
        );
        AUTO_ATTACKER = KeyMappingHelper.registerKeyMapping(
            new KeyMapping("Auto attacker", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_UNKNOWN, CATEGORY)
        );
        TESTING_KEYBIND = KeyMappingHelper.registerKeyMapping(
            new KeyMapping("Keybind for testing pourposes, DONT TOUCH!!!", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_UNKNOWN, CATEGORY)
        );
    }
}