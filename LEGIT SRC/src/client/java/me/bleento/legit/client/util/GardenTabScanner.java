package me.bleento.legit.client.util;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.PlayerListEntry;
import net.minecraft.text.Text;

import java.util.Collection;
import java.util.HashSet;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class GardenTabScanner {

    // --- PEST PATTERNS ---
    private static final Pattern PEST_ALIVE_PATTERN = Pattern.compile("Alive:\\s*(\\d+)");
    private static final Pattern PEST_PLOTS_PATTERN = Pattern.compile("Plots:\\s*(.*)");

    // --- STATE ---
    private static int lastPestCount = -1;
    private static Set<String> lastPestPlots = new HashSet<>();
    private static boolean inGarden = false;

    // Delay to prevent chat spam on load
    private static int initialDelay = 100;

    public static void register() {
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (initialDelay > 0) initialDelay--;
            else scanTabList(client);
        });
    }

    private static void scanTabList(MinecraftClient client) {
        if (client.player == null || client.getNetworkHandler() == null) return;

        Collection<PlayerListEntry> entries = client.getNetworkHandler().getPlayerList();

        // Data for this tick
        int currentPestCount = 0;
        Set<String> currentPestPlots = new HashSet<>();
        boolean foundGardenData = false;

        // --- SCAN LOOP ---
        for (PlayerListEntry entry : entries) {
            Text displayName = entry.getDisplayName();
            if (displayName == null) continue;

            String cleanLine = displayName.getString().trim();

            // 1. CHECK PEST COUNT (Alive: X)
            Matcher aliveMatcher = PEST_ALIVE_PATTERN.matcher(cleanLine);
            if (aliveMatcher.find()) {
                try {
                    currentPestCount = Integer.parseInt(aliveMatcher.group(1));
                } catch (Exception e) {}
                foundGardenData = true;
                continue;
            }

            // 2. CHECK PEST PLOTS (Plots: 1, 2, 3)
            Matcher plotsMatcher = PEST_PLOTS_PATTERN.matcher(cleanLine);
            if (plotsMatcher.find()) {
                String[] parts = plotsMatcher.group(1).split(",");
                for (String part : parts) {
                    if (!part.trim().isEmpty()) currentPestPlots.add(part.trim());
                }
                foundGardenData = true;
            }
        }

        // --- UPDATE LOGIC ---

        if (foundGardenData) {
            inGarden = true;

            // PEST ALERTS
            boolean pestChanged = (currentPestCount != lastPestCount) || !currentPestPlots.equals(lastPestPlots);

            if (pestChanged) {
                if (currentPestCount == 0 && currentPestPlots.isEmpty()) {
                    // Only say "Cleared" if we previously had pests
                    if (lastPestCount > 0) {
                        client.player.sendMessage(Text.literal("§a[Garden] Pests cleared!"), false);
                    }
                } else {
                    String plotString = currentPestPlots.isEmpty() ? "None" : String.join(", ", currentPestPlots);
                    client.player.sendMessage(Text.literal("§c[Pests] §fAlive: §b" + currentPestCount + " §f| Plots: §e" + plotString), false);
                }
                lastPestCount = currentPestCount;
                lastPestPlots = currentPestPlots;
            }
        } else {
            // Not in Garden (or tab list not loaded), reset state
            if (inGarden) {
                inGarden = false;
                lastPestCount = -1;
                lastPestPlots.clear();
            }
        }
    }
}
