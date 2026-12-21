package me.bleento.legit.client.controllers;

import net.minecraft.client.MinecraftClient;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.network.packet.c2s.play.ClickSlotC2SPacket;
import net.minecraft.network.packet.c2s.play.CommandExecutionC2SPacket;
import net.minecraft.network.packet.c2s.play.UpdateSelectedSlotC2SPacket;
import net.minecraft.registry.Registries;
import net.minecraft.screen.slot.Slot;
import net.minecraft.screen.slot.SlotActionType;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;

public class PlayerController {
    public static final MinecraftClient minecraftClient = MinecraftClient.getInstance();

    public static void moveForward(boolean enabled) {
        minecraftClient.options.forwardKey.setPressed(enabled);
    }
    public static void sprint(boolean enabled) {
        minecraftClient.options.sprintKey.setPressed(enabled);
    }
    public static void moveBackwards(boolean enabled) {
        minecraftClient.options.backKey.setPressed(enabled);
    }
    public static void moveLeft(boolean enabled) {
        minecraftClient.options.leftKey.setPressed(enabled);
    }
    public static void moveRight(boolean enabled) {
        minecraftClient.options.rightKey.setPressed(enabled);
    }
    public static void jump() {
        minecraftClient.options.jumpKey.setPressed(true);
        minecraftClient.options.jumpKey.setPressed(false);
    }
    public static void jumpHold(boolean enabled) {
        minecraftClient.options.jumpKey.setPressed(enabled);
    }
    public static void sneak(boolean enabled) {
        minecraftClient.options.sneakKey.setPressed(enabled);
    }
    public static void stopMovement() {
        minecraftClient.options.forwardKey.setPressed(false);
        minecraftClient.options.backKey.setPressed(false);
        minecraftClient.options.leftKey.setPressed(false);
        minecraftClient.options.rightKey.setPressed(false);
        minecraftClient.options.jumpKey.setPressed(false);
        minecraftClient.options.sneakKey.setPressed(false);
        minecraftClient.options.sprintKey.setPressed(false);
    }
    public static void stopAllInput(){
        minecraftClient.options.forwardKey.setPressed(false);
        minecraftClient.options.backKey.setPressed(false);
        minecraftClient.options.leftKey.setPressed(false);
        minecraftClient.options.rightKey.setPressed(false);
        minecraftClient.options.jumpKey.setPressed(false);
        minecraftClient.options.sneakKey.setPressed(false);
        minecraftClient.options.sprintKey.setPressed(false);
        minecraftClient.options.attackKey.setPressed(false);
        minecraftClient.options.useKey.setPressed(false);
    }
    public static void attack(boolean enabled) {
        minecraftClient.options.attackKey.setPressed(enabled);
    }
    public static void use(boolean enabled) {
        minecraftClient.options.useKey.setPressed(enabled);
    }
    public static void sendTitle(String title, Formatting... format) {
        if (minecraftClient.player != null)
            minecraftClient.execute(() -> minecraftClient.inGameHud.setTitle(Text.literal(title).formatted(format)));
    }
    public static void echo(String message, Formatting... format) {
        if (minecraftClient.player != null)
            minecraftClient.execute(() -> minecraftClient.player.sendMessage(Text.literal(message).formatted(format), false));
    }
    public static void sendChatMessage(String message) {
        if (minecraftClient.player != null && minecraftClient.getNetworkHandler() != null)
            minecraftClient.execute(() -> minecraftClient.getNetworkHandler().sendChatMessage(message));
    }
    public static void executeCommand(String command) {
        if (minecraftClient.player != null && minecraftClient.getNetworkHandler() != null)
            minecraftClient.execute(() -> minecraftClient.getNetworkHandler().sendPacket(new CommandExecutionC2SPacket(command)));
    }
    public static void clickSlot(int slot, int button, SlotActionType type) {
        ///button - 0 - left, 1 - right
        if (minecraftClient.player != null && minecraftClient.player.currentScreenHandler != null && minecraftClient.getNetworkHandler() != null)
            minecraftClient.execute(() -> minecraftClient.getNetworkHandler().sendPacket(
                    new ClickSlotC2SPacket(
                            minecraftClient.player.currentScreenHandler.syncId,
                            minecraftClient.player.currentScreenHandler.getRevision(),
                            (short) slot,
                            (byte) button,
                            type,
                            new Int2ObjectOpenHashMap<>(),
                            null
                    )
            ));
    }
    public static int findSlot(String itemName) {
        if (minecraftClient.player == null || minecraftClient.player.currentScreenHandler == null) {
            return -1;
        }
        for (Slot slot : minecraftClient.player.currentScreenHandler.slots) {
            if (slot.hasStack()) {

                String id = Registries.ITEM.getId(slot.getStack().getItem()).toString().toLowerCase();
                if (id.contains(itemName)) {
                    return slot.id;
                }
            }
        }

        // 5. Return -1 if the item was not found
        return -1;
    }
    public static void hotbarSelectSlot(int slotNumber) {
        if (slotNumber < 0 || slotNumber > 8) return;
        if (getEquippedItemSlot() == slotNumber) return;
        minecraftClient.player.getInventory().setSelectedSlot(slotNumber);
        minecraftClient.getNetworkHandler().sendPacket(
                new UpdateSelectedSlotC2SPacket(slotNumber)
        );
    }
    public static int getSlotWithItemInHotbar(String search) {
        for (int slot = 0; slot < 9; slot++) {
            ItemStack stack = minecraftClient.player.getInventory().getStack(slot);
            if (!stack.isEmpty()) {
                if (stack.getName().getString().toLowerCase().contains(search.toLowerCase())) {
                    return slot;
                }
            }
        }
        return -1;
    }
    public static int getSlotWithItem(String search) {
        for (int slot = 0; slot < 36; slot++) {
            ItemStack stack = minecraftClient.player.getInventory().getStack(slot);
            if (!stack.isEmpty()) {
                if (stack.getName().getString().toLowerCase().contains(search.toLowerCase())) {
                    return slot;
                }
            }
        }
        return -1;
    }
    public static boolean hasItemInHotbar(String search) {
        ClientPlayerEntity player = minecraftClient.player;
        if (player == null) return false;

        for (int i = 0; i < 9; i++) { //0-8
            ItemStack stack = player.getInventory().getStack(i);
            if (!stack.isEmpty()) {
                String itemName = stack.getName().getString().toLowerCase();
                if (itemName.contains(search.toLowerCase())) {
                    return true;
                }
            }
        }
        return false;
    }
    public static boolean hasItem(String search) {
        ClientPlayerEntity player = minecraftClient.player;
        if (player == null) return false;

        for (int i = 0; i < 36; i++) {
            ItemStack stack = player.getInventory().getStack(i);
            if (!stack.isEmpty()) {
                String itemName = stack.getName().getString().toLowerCase();
                if (itemName.contains(search.toLowerCase())) {
                    return true;
                }
            }
        }
        return false;
    }
    public static int getItemsSlot(String[] items) {
        for (int slot = 0; slot < 36; slot++) {
            ItemStack stack = minecraftClient.player.getInventory().getStack(slot);
            if (!stack.isEmpty()) {
                String itemName = stack.getName().getString().toLowerCase();

                // Iterate through the array of search terms
                for (String search : items) {
                    if (itemName.contains(search.toLowerCase())) {
                        return slot; // Return the first slot that matches ANY of the items
                    }
                }
            }
        }
        return -1;
    }
    public static int getEquippedItemSlot(){
        ClientPlayerEntity player = minecraftClient.player;
        if (player == null) return -1;
        return player.getInventory().getSelectedSlot();
    }
}
