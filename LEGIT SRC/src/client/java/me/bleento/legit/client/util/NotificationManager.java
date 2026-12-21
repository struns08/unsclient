package me.bleento.legit.client.util;

import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.text.Text;
import net.minecraft.util.math.MathHelper;

public class NotificationManager {

    private static String currentMessage = "";
    private static long startTime = 0;
    private static long expiryTime = 0;

    // Duration of the slide animation
    private static final long ANIM_DURATION = 500;

    // Colors
    private static final int BACKGROUND_COLOR = 0x000000;
    private static final int OUTLINE_COLOR = 0xFFFFFF;
    private static final int TEXT_COLOR = 0xFFFFFF;

    public static void show(String message, int seconds) {
        currentMessage = message;
        startTime = System.currentTimeMillis();
        expiryTime = startTime + (seconds * 1000L);
    }

    public static void register() {
        HudRenderCallback.EVENT.register((context, tickCounter) -> {
            long now = System.currentTimeMillis();

            if (now > expiryTime || currentMessage.isEmpty()) {
                return;
            }

            // 1. Calculate Animation Progress (0.0 to 1.0)
            float progress = 1.0f;
            long timeAlive = now - startTime;
            long timeLeft = expiryTime - now;

            // IS OPENING? (Slide IN)
            if (timeAlive < ANIM_DURATION) {
                // 0.0 (start) -> 1.0 (finished)
                progress = (float) timeAlive / ANIM_DURATION;
            }
            // IS CLOSING? (Slide OUT)
            else if (timeLeft < ANIM_DURATION) {
                // 1.0 (start) -> 0.0 (finished)
                progress = (float) timeLeft / ANIM_DURATION;
            }

            // Clamp and Smooth (Optional: Makes movement look less robotic)
            // This curve makes it start fast and slow down at the end
            progress = MathHelper.clamp(progress, 0.0f, 1.0f);
            float animationValue = (float) Math.pow(progress, 0.5);

            // 2. Setup Dimensions
            MinecraftClient client = MinecraftClient.getInstance();
            TextRenderer textRenderer = client.textRenderer;
            int screenWidth = context.getScaledWindowWidth();
            int screenHeight = context.getScaledWindowHeight();

            Text text = Text.of(currentMessage);
            int textWidth = textRenderer.getWidth(text);
            int textHeight = textRenderer.fontHeight;
            int padding = 6;

            // 3. Calculate Slide Offset
            // When progress is 1.0 (fully visible), offset is 0.
            // When progress is 0.0 (invisible), offset is enough to push it off screen.
            float maxSlideDistance = textWidth + 40.0f; // Width + extra space
            float xOffset = maxSlideDistance * (1.0f - animationValue);

            // 4. Calculate Final Positions
            // Target X (Resting position)
            int targetX = screenWidth - textWidth - 15;
            // Actual X (Target + Offset)
            int x = (int) (targetX + xOffset);
            int y = screenHeight - textHeight - 15;

            // Box Coordinates
            int boxX1 = x - padding;
            int boxY1 = y - padding;
            int boxX2 = x + textWidth + padding;
            int boxY2 = y + textHeight + padding;

            // 5. Colors (We keep the Fade In/Out for alpha too, looks nicer mixed)
            int alphaInt = (int) (animationValue * 255);
            if (alphaInt <= 4) return;

            int bgColor = ((int)(animationValue * 180) << 24) | BACKGROUND_COLOR;
            int outlineColor = (alphaInt << 24) | OUTLINE_COLOR;
            int textColor = (alphaInt << 24) | TEXT_COLOR;

            // 6. DRAW
            // Background
            context.fill(boxX1, boxY1, boxX2, boxY2, bgColor);

            // Outline
            context.fill(boxX1, boxY1, boxX2, boxY1 + 1, outlineColor); // Top
            context.fill(boxX1, boxY2 - 1, boxX2, boxY2, outlineColor); // Bottom
            context.fill(boxX1, boxY1, boxX1 + 1, boxY2, outlineColor); // Left
            context.fill(boxX2 - 1, boxY1, boxX2, boxY2, outlineColor); // Right

            // Text
            context.drawTextWithShadow(textRenderer, text, x, y, textColor);
        });
    }
}
