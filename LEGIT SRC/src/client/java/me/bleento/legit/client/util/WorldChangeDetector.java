package me.bleento.legit.client.util;

import me.bleento.legit.client.assets.enums.MiningScriptState;
import me.bleento.legit.client.controllers.MiningController;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.world.ClientWorld;

public class WorldChangeDetector {
    private static ClientWorld lastWorld = null;
    private static boolean firstJoin = true;

    public static void register() {
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (client.world == null) return;
            if (client.world != lastWorld) {
                if (!firstJoin && lastWorld != null)
                {
                    MiningController.currentScriptState = MiningScriptState.NONE;
                    NotificationManager.show("§e⚠ World Changed!", 3);
                }
                lastWorld = client.world;
                firstJoin = false;
            }
        });
    }
}