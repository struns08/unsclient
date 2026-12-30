package dev.uns.client.dungeon;

import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

/** Local dungeon output bypasses Fabric's incoming server-message events. */
final class DungeonChat {
    static void add(Component message) {
        var client=Minecraft.getInstance();
        if(client.player!=null) client.gui.hud.getChat().addClientSystemMessage(message);
    }
    private DungeonChat() {}
}
