package me.bleento.legit.client.util;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.item.ItemStack;
import net.minecraft.screen.ScreenHandler;
import net.minecraft.screen.slot.Slot;
import net.minecraft.text.Text;

public class GUISlotsScanner {

    // Helper variable to prevent spamming chat 20 times a second
    private static Screen lastScannedScreen = null;

    /**
     * Call this method every tick. It handles the logic of checks
     * and only runs the scan when a NEW container screen is opened.
     */
    public static void tick() {
        MinecraftClient client = MinecraftClient.getInstance();
        Screen currentScreen = client.currentScreen;

        // If no screen is open, reset our memory so we can scan again later
        if (currentScreen == null) {
            lastScannedScreen = null;
            return;
        }

        // 1. Check if the screen is a Container (HandledScreen)
        // 2. Check if we have already scanned this exact screen instance
        if (currentScreen instanceof HandledScreen && currentScreen != lastScannedScreen) {

            // It's a new screen! Run the scan.
            scanContent(client, (HandledScreen<?>) currentScreen);

            // Mark this screen as scanned
            lastScannedScreen = currentScreen;
        }
    }

    private static void scanContent(MinecraftClient client, HandledScreen<?> handledScreen) {
        ScreenHandler handler = handledScreen.getScreenHandler();
        boolean foundItem = false;

        // Print the title of the container
        String title = handledScreen.getTitle().getString();
        client.player.sendMessage(Text.literal("§e--- Scanned: " + title + " ---"), false);

        for (Slot slot : handler.slots) {
            // Skip player inventory slots
            if (slot.inventory == client.player.getInventory()) {
                continue;
            }

            if (slot.hasStack()) {
                ItemStack stack = slot.getStack();
                String itemName = stack.getName().getString();
                int count = stack.getCount();

                // Get the slot index (ID)
                int slotId = slot.id;

                // CHANGED: Added "Slot #:" to the output
                client.player.sendMessage(Text.literal("§fSlot " + slotId + ": §b" + count + "x " + itemName), false);
                foundItem = true;
            }
        }

        if (!foundItem) {
            client.player.sendMessage(Text.literal("§7(Container is empty)"), false);
        }
    }
}
