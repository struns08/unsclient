package me.bleento.legit.client.util;

import me.bleento.legit.client.controllers.PlayerController;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.text.Text;

/**
 * Utility class for detecting chest-like GUIs by title
 * and sending a one-time local message when detected.
 */
public class ContainerTitleDetector {

    // Store the title of the last detected GUI
    private static String lastDetectedGui = null;

    /**
     * Checks if the currently open screen has the given title.
     *
     * @param titleToCheck The title string to match (case-sensitive)
     * @return true if a GUI is open and matches the title
     */
    public static boolean checkGuiOpened(String titleToCheck) {
        Screen currentScreen = PlayerController.minecraftClient.currentScreen;

        if (currentScreen == null) return false;

        String screenTitle = currentScreen.getTitle().getString().toLowerCase();
        return screenTitle.equals(titleToCheck);
    }

    /**
     * Sends a local message to the player once when the specified GUI is opened.
     * Will not send again until the GUI is closed and reopened.
     *
     * @param titleToCheck The GUI title to check
     */
    public static void echoGuiDetectedOnce(String titleToCheck) {
        if (PlayerController.minecraftClient.player == null) return;

        Screen currentScreen = PlayerController.minecraftClient.currentScreen;

        if (currentScreen == null) {
            // GUI is closed, reset last detected
            lastDetectedGui = null;
            return;
        }

        String screenTitle = currentScreen.getTitle().getString();

        if (screenTitle.equals(titleToCheck)) {
            // Only send message if this GUI wasn't already detected
            if (!titleToCheck.equals(lastDetectedGui)) {
                PlayerController.minecraftClient.player.sendMessage(Text.literal(titleToCheck + " GUI is open!"), false);
                lastDetectedGui = titleToCheck;
            }
        } else {
            // Different GUI, reset last detected
            lastDetectedGui = null;
        }
    }
}
