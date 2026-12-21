package me.bleento.legit.mixin;

import me.bleento.legit.client.assets.enums.MiningScriptState;
import me.bleento.legit.client.controllers.MiningController;
import me.bleento.legit.client.controllers.PlayerController;
import me.bleento.legit.client.util.NotificationManager;
import net.minecraft.client.Keyboard;
import net.minecraft.client.input.KeyInput;
import org.lwjgl.glfw.GLFW;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.Set;

@Mixin(Keyboard.class)
public class KeyboardMixin {
    //List of keys that get ignored when stopping scripts
    @Unique
    private static final Set<Integer> IGNORED_KEYS = Set.of(
            GLFW.GLFW_KEY_GRAVE_ACCENT, //'`' - freelook key
            GLFW.GLFW_KEY_MENU, //windows button
            GLFW.GLFW_KEY_RIGHT_SHIFT,
            GLFW.GLFW_KEY_ESCAPE,
            GLFW.GLFW_KEY_LEFT_SUPER,
            GLFW.GLFW_KEY_UNKNOWN
    );
    //Disables mining scripts if any keyboard input is given
    @Inject(method = "onKey", at = @At("HEAD"), cancellable = true)
    private void onKey(long window, int action, KeyInput input, CallbackInfo ci) {

        if (action == 1 && MiningController.currentScriptState != MiningScriptState.NONE)
        {
            if (IGNORED_KEYS.contains(input.getKeycode())) {
                return;
            }
            MiningController.currentScriptState = MiningScriptState.NONE;
            PlayerController.stopAllInput();
            NotificationManager.show("§e⚠ Script stopped by user! (Key input)", 3);
            ci.cancel();
        }
    }
}
