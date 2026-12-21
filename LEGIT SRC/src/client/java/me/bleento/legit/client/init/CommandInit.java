package me.bleento.legit.client.init;

import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import me.bleento.legit.client.util.ClientCommands;

public class CommandInit {
    public static void init() {
        ClientCommandRegistrationCallback.EVENT.register((dispatcher, registryAccess) -> ClientCommands.register(dispatcher));
    }
}