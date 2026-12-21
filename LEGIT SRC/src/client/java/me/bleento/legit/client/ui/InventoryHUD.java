package me.bleento.legit.client.ui;

import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;

public class InventoryHUD {

    private static final float ITEM_SCALE = 0.90f;

    public static void register() {
        HudRenderCallback.EVENT.register((context, tickCounter) -> {
            MinecraftClient client = MinecraftClient.getInstance();
            if (client.player == null) return;

            int startX = 10;
            int startY = 10;
            int slotSize = 18;

            // 1. Draw Main Inventory
            for (int i = 9; i < 36; i++) {
                drawSlot(context, client, i, startX, startY, slotSize, false);
            }

            // 2. Draw Hotbar
            int hotbarY = startY + (3 * slotSize) + 4;
            for (int i = 0; i < 9; i++) {
                drawSlot(context, client, i, startX, hotbarY, slotSize, true);
            }
        });
    }
    private static void drawSlot(DrawContext context, MinecraftClient client, int slotIndex, int startX, int startY, int slotSize, boolean isHotbar) {
        PlayerEntity player = client.player;
        ItemStack stack = player.getInventory().getStack(slotIndex);

        int col, row;
        if (isHotbar) {
            col = slotIndex;
            row = 0;
        } else {
            int relativeIndex = slotIndex - 9;
            col = relativeIndex % 9;
            row = relativeIndex / 9;
        }

        int x = startX + (col * slotSize);
        int y = startY + (row * slotSize);

        // --- 1. Draw Background (Unscaled) ---
        context.fill(x, y, x + slotSize, y + slotSize, 0x80000000);

        int borderColor = 0x50FFFFFF;
        context.fill(x, y, x + slotSize, y + 1, borderColor); // Top
        context.fill(x, y + slotSize - 1, x + slotSize, y + slotSize, borderColor); // Bottom
        context.fill(x, y, x + 1, y + slotSize, borderColor); // Left
        context.fill(x + slotSize - 1, y, x + slotSize, y + slotSize, borderColor); // Right

        // --- 2. Draw Item (Scaled) ---
        if (!stack.isEmpty()) {
            // Get matrices using 'var' to avoid type mismatch errors
            var matrices = context.getMatrices();

            // Calculate Center
            float centerX = x + 9.0f;
            float centerY = y + 9.0f;

            // --- A. APPLY TRANSFORMATION ---
            // We use 2D calls only (no Z coordinate)
            // 1. Move to center
            matrices.translate(centerX, centerY);
            // 2. Shrink
            matrices.scale(ITEM_SCALE, ITEM_SCALE);
            // 3. Move back (relative to the scaled center)
            matrices.translate(-centerX, -centerY);

            // --- B. DRAW ---
            context.drawItem(stack, x + 1, y + 1);
            context.drawStackOverlay(client.textRenderer, stack, x + 1, y + 1);

            // --- C. REVERSE TRANSFORMATION (Manual Pop) ---
            // Since we can't use push/pop, we must mathematically undo the changes
            // so the next slot isn't messed up.
            // ORDER MATTERS: Reverse of the above steps.

            // 1. Undo "Move back"
            matrices.translate(centerX, centerY);
            // 2. Undo "Shrink" (Scale by 1/scale)
            matrices.scale(1.0f / ITEM_SCALE, 1.0f / ITEM_SCALE);
            // 3. Undo "Move to center"
            matrices.translate(-centerX, -centerY);
        }
    }
}
