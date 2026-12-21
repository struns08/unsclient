package me.bleento.legit.client.ui;

import me.bleento.legit.client.controllers.FishingController;
import me.bleento.legit.client.controllers.PlayerController;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.text.Text;

import java.util.concurrent.TimeUnit;

public class FishingHUD {

    private static long startTime = System.currentTimeMillis();

    public static void setStartTime(long st)
    {
        startTime = st;
    }

    public static void register() {
        HudRenderCallback.EVENT.register((drawContext, tickDelta) -> {

            if (PlayerController.minecraftClient.player == null)
                return;
            if (!FishingController.isEnabled())
                return;

            long elapsed = System.currentTimeMillis() - startTime;
            long minutes = TimeUnit.MILLISECONDS.toMinutes(elapsed);
            long seconds = TimeUnit.MILLISECONDS.toSeconds(elapsed) % 60;

            double hours = elapsed / 3600000.0;
            int CPH = 0;
            if (hours > 0.0001) {
                CPH = (int) (FishingController.getCatches() / hours);
            }

            // Format strings
            String timeString = String.format("Time: %02d:%02d", minutes, seconds);
            String catchesString = "Catches: " + FishingController.getCatches();
            String cphString = "CPH: " + CPH;

            Text timeText = Text.literal(timeString);
            Text catchesText = Text.literal(catchesString);
            Text cphText = Text.literal(cphString);

            TextRenderer textRenderer = PlayerController.minecraftClient.textRenderer;

            // Calculate dimensions
            int widthTime = textRenderer.getWidth(timeText);
            int widthCatches = textRenderer.getWidth(catchesText);
            int widthCph = textRenderer.getWidth(cphText);
            int maxWidth = Math.max(widthTime, Math.max(widthCatches, widthCph));

            int padding = 5;
            int lineHeight = textRenderer.fontHeight;
            int totalHeight = (lineHeight * 3) + 4; // 3 lines, +4 for spacing (2 gaps of 2px)

            int boxX = 6;
            int boxY = 6;
            int boxWidth = maxWidth + (padding * 2);
            int boxHeight = totalHeight + (padding * 2);

            // Colors
            int backgroundColor = 0x80000000; // Semi-transparent black (approx 50% opacity)
            int outlineColor = 0xFFFFFF00; // Yellow (Fully opaque)

            // Draw Background (Rounded - Chamfered Corners)
            // Vertical rect (missing left/right edges at corners)
            drawContext.fill(boxX, boxY + 1, boxX + boxWidth, boxY + boxHeight - 1, backgroundColor);
            // Horizontal rect (missing top/bottom edges at corners)
            drawContext.fill(boxX + 1, boxY, boxX + boxWidth - 1, boxY + boxHeight, backgroundColor);

            // Draw Outline (Rounded)
            // Top Line
            drawContext.fill(boxX + 1, boxY - 1, boxX + boxWidth - 1, boxY, outlineColor);
            // Bottom Line
            drawContext.fill(boxX + 1, boxY + boxHeight, boxX + boxWidth - 1, boxY + boxHeight + 1, outlineColor);
            // Left Line
            drawContext.fill(boxX - 1, boxY + 1, boxX, boxY + boxHeight - 1, outlineColor);
            // Right Line
            drawContext.fill(boxX + boxWidth, boxY + 1, boxX + boxWidth + 1, boxY + boxHeight - 1, outlineColor);

            // Draw Text
            int textX = boxX + padding;
            int textYTime = boxY + padding;
            int textYCatches = textYTime + lineHeight + 2;
            int textYCph = textYCatches + lineHeight + 2;

            int textColor = 0xFF00FF00; // Green

            drawContext.drawTextWithShadow(textRenderer, timeText, textX, textYTime, textColor);
            drawContext.drawTextWithShadow(textRenderer, catchesText, textX, textYCatches, textColor);
            drawContext.drawTextWithShadow(textRenderer, cphText, textX, textYCph, textColor);
        });
    }
}
