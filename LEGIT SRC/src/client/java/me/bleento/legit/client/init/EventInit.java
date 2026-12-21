package me.bleento.legit.client.init;

import me.bleento.legit.client.assets.enums.MiningScriptState;
import me.bleento.legit.client.controllers.FishingController;
import me.bleento.legit.client.controllers.FreelookController;
import me.bleento.legit.client.controllers.PlayerController;
import me.bleento.legit.client.ui.FishingHUD;
import me.bleento.legit.client.ui.InventoryHUD;
import me.bleento.legit.client.ui.MainGUIScreen;
import me.bleento.legit.client.util.*;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderEvents;
import me.bleento.legit.client.controllers.MiningController;

public class EventInit {
    public static void init() {
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            MiningController.tick();
            FishingController.tick();
            if(Keybinds.OPEN_GUI.wasPressed())
            {
                MainGUIScreen.toggleMainGUIScreen(PlayerController.minecraftClient);
            }
            if(Keybinds.FREELOOK.wasPressed()) {
                FreelookController.toggle();
            }
        });

        WorldRenderEvents.BEFORE_ENTITIES.register(context -> {
            if (MiningController.currentScriptState == MiningScriptState.RED_SAND || MiningController.currentScriptState == MiningScriptState.END_STONE) {
                MiningController.updateRotation();
            }
        });

        FishingHUD.register();
        InventoryHUD.register();
        NotificationManager.register();
        WorldChangeDetector.register();
    }
}