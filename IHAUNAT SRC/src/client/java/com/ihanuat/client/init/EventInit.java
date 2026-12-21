package com.ihanuat.client.init;

import com.ihanuat.client.controllers.*;
import com.ihanuat.client.keybinds.*;
import com.ihanuat.client.GUI.MainGUIScreen;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;

public class EventInit {
    public static void init() {
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if(Keybinds.FREELOOK.consumeClick())
            {
                FreelookController.toggle();
            }
            if(Keybinds.OPEN_GUI.consumeClick())
            {
                client.gui.setScreen(new MainGUIScreen());
            }
            if(Keybinds.TESTING_KEYBIND.consumeClick())
            {
                GardenController.farmWCPN();
            }
            AutoAttackController.tick();
            GardenController.tick();
        });
    }
}