package me.bleento.legit.client.init;

import me.bleento.legit.client.data.ConfigManager;

public class ConfigInit {
    public static void init(){
        ConfigManager.load();
        Runtime.getRuntime().addShutdownHook(
                new Thread(ConfigManager::save)
        );
    }
}
