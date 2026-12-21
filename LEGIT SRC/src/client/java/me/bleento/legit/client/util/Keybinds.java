package me.bleento.legit.client.util;

import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import org.lwjgl.glfw.GLFW;

public class Keybinds {
    public static final Keybinds INSTANCE = new Keybinds();

    public static KeyBinding OPEN_GUI;
    public static KeyBinding FREELOOK;

    public static void register() {
        OPEN_GUI = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "Open GUI Key",
                InputUtil.Type.KEYSYM,
                GLFW.GLFW_KEY_RIGHT_SHIFT,
                KeyBinding.Category.MISC
        ));
        FREELOOK = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "Freelook camera",
                InputUtil.Type.KEYSYM,
                GLFW.GLFW_KEY_GRAVE_ACCENT, //Tilda key '`'
                KeyBinding.Category.MISC
        ));
    }
}
