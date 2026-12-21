package me.bleento.legit.client;

import me.bleento.legit.client.init.CommandInit;
import me.bleento.legit.client.init.ConfigInit;
import me.bleento.legit.client.init.EventInit;
import me.bleento.legit.client.init.KeybindInit;
import me.bleento.legit.client.render.DebugRenderer;
import net.fabricmc.api.ClientModInitializer;


public class LegitClient implements ClientModInitializer {

    @Override
    public void onInitializeClient() {
        CommandInit.init();
        EventInit.init();
        KeybindInit.init();
        ConfigInit.init();
        DebugRenderer.init();
    }
}
