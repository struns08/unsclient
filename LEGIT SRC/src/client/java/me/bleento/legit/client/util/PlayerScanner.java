package me.bleento.legit.client.util;

import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.text.Text;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

public class PlayerScanner {

    // Variable to track when we last sent the command (to prevent spam)
    private static long lastCommandTime = 0;
    // Cooldown in milliseconds (2000ms = 2 seconds)
    private static final long COOLDOWN = 2000;

    public static void register() {
        HudRenderCallback.EVENT.register((context, tickCounter) -> {
            MinecraftClient client = MinecraftClient.getInstance();

            if (client.world == null || client.player == null) return;

            List<PlayerEntity> players = new ArrayList<>(client.world.getPlayers());
            players.remove(client.player);
            players.sort(Comparator.comparingDouble(p -> p.distanceTo(client.player)));

            int x = 10;
            int y = 10;
            int color = 0xFFFFFFFF;

            context.drawTextWithShadow(client.textRenderer, Text.of("§bNearby Players:"), x, y, color);
            y += 12;

            if (players.isEmpty()) {
                context.drawTextWithShadow(client.textRenderer, Text.of("§7None"), x, y, color);
            } else {
                for (PlayerEntity player : players) {
                    float distance = player.distanceTo(client.player);
                    String nameColor = "§a"; // Default Green

                    // LOGIC: If closer than 10 meters
                    if (distance <= 10.0f) {
                        nameColor = "§c"; // Turn Red visually

                        // CHECK COOLDOWN: Has it been 2 seconds since the last command?
                        long currentTime = System.currentTimeMillis();
                        if (currentTime - lastCommandTime > COOLDOWN) {

                            // Send the command "/is"
                            // Note: Do NOT include the "/" when using sendChatCommand
                            if (client.getNetworkHandler() != null) {
                                client.getNetworkHandler().sendChatCommand("is");
                                System.out.println("Executing /is due to proximity!");
                            }

                            // Update the timer
                            lastCommandTime = currentTime;
                        }
                    }

                    String text = nameColor + player.getName().getString() +
                            " §7[" + String.format("%.1f", distance) + "m]";

                    context.drawTextWithShadow(client.textRenderer, Text.of(text), x, y, color);
                    y += 10;
                }
            }
        });
    }
}
