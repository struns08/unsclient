package dev.uns.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.multiplayer.chat.GuiMessage;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.resources.Identifier;

public final class CustomChat {
    private static final FontDescription SPACE_GROTESK = new FontDescription.Resource(Identifier.fromNamespaceAndPath("uns", "custom_space_bold"));
    private static final FontDescription ARIAL = new FontDescription.Resource(Identifier.fromNamespaceAndPath("uns", "arial_bold"));
    private static final FontDescription LEXEND = new FontDescription.Resource(Identifier.fromNamespaceAndPath("uns", "lexend_semibold"));
    // Append new faces so existing saved choices keep their indices.
    static final String[] FACE_NAMES = {"Space Grotesk Bold", "Arial Bold", "Minecraft", "Lexend"};
    static int faceChoice() { return UnsClient.STATS.option("customGameFontFace", 1, FACE_NAMES.length); }
    public static FontDescription face() {
        return switch (faceChoice()) {
            case 1 -> ARIAL;
            case 2 -> net.minecraft.network.chat.Style.EMPTY.getFont();
            case 3 -> LEXEND;
            default -> SPACE_GROTESK;
        };
    }
    public static double lineSpacing(double vanilla) {
        // Allow 11 pixels for accents, descenders and shadows, respecting wider user spacing.
        if ((!enabled() && !globalFont()) || faceChoice() == 2) return vanilla;
        return Math.max(vanilla, 2.0 / 9.0);
    }
    private static float panelHeight;
    private static long lastFrame;
    private static final ThreadLocal<Boolean> HOTBAR_FONT = ThreadLocal.withInitial(() -> false);
    public static void hotbarFont(boolean active) { if (active) HOTBAR_FONT.set(true); else HOTBAR_FONT.remove(); }
    public static boolean hotbarFont() { return HOTBAR_FONT.get(); }
    public static boolean enabled() { return UnsClient.STATS.flag("customChat", false); }
    public static boolean globalFont() { return UnsClient.STATS.flag("customGameFont", false); }
    public static boolean open() { return Minecraft.getInstance().gui.screen() instanceof ChatScreen; }
    public static boolean peek() {
        return enabled() && UnsClient.chatPeekKey != null && UnsClient.chatPeekKey.isDown()
            && Minecraft.getInstance().gui.screen() == null;
    }
    public static double scale() {
        return enabled() ? Math.clamp(UnsClient.STATS.option("customChatSize", 100, 151), 60, 150) / 100d
            : Minecraft.getInstance().options.chatScale().get();
    }
    public static int width() {
        return Math.min((int)(266 * scale()), Math.max(32, Minecraft.getInstance().getWindow().getGuiScaledWidth() - 20));
    }
    public static int history() { return Math.clamp(UnsClient.STATS.option("customChatHistory", 30, 61), 5, 60); }
    public static int fade() { return Math.clamp(UnsClient.STATS.option("customChatFade", 10, 61), 1, 60); }
    public static int opacity() { return UnsClient.STATS.option("customChatOpacity", 60, 101); }
    public static boolean compact() { return enabled() && UnsClient.STATS.flag("customChatCompact", false); }
    public static void refresh() {
        var client = Minecraft.getInstance();
        if (client != null && client.gui != null) client.gui.hud.getChat().rescaleChat();
    }
    public static int alphaColor(int color, float alpha) {
        return (Math.round((color >>> 24) * Math.clamp(alpha, 0, 1)) << 24) | (color & 0xffffff);
    }
    public static float alpha(int age) {
        int lifetime = fade() * 20;
        float entrance = Math.clamp((age + 1) / 4f, 0, 1);
        float exit = Math.clamp((lifetime - age) / 14f, 0, 1);
        return entrance * exit * exit;
    }
    private static int visibleHistory(int lineHeight) {
        int screenHeight = Minecraft.getInstance().getWindow().getGuiScaledHeight();
        return Math.max(1, Math.min(history(), (int)((screenHeight - 66) / scale() / lineHeight)));
    }
    public static int lineLimit(int lineHeight) {
        return open() || peek() ? visibleHistory(lineHeight) : Math.min(7, visibleHistory(lineHeight));
    }
    private static int bottom(int height) { return (int)Math.floor((height - 40) / scale()); }
    public static void panel(GuiGraphicsExtractor graphics, int ticks, ChatComponent.DisplayMode mode,
                             java.util.List<GuiMessage.Line> lines, int lineHeight) {
        if (mode.showRestrictedPrompt) return;
        if (!mode.foreground && open()) return;
        boolean expanded = mode.foreground || peek();
        int count = expanded ? lineLimit(lineHeight) : 0;
        float visibility = expanded ? 1 : 0;
        if (!expanded) {
            for (int i = 0; i < Math.min(lines.size(), lineLimit(lineHeight)); i++) {
                float alpha = alpha(ticks - lines.get(i).parent().addedTime());
                if (alpha > 0) count = i + 1;
                visibility = Math.max(visibility, alpha);
            }
        }
        long now = System.nanoTime();
        float elapsed = Math.min(.05f, (now - lastFrame) / 1_000_000_000f);
        if (now - lastFrame > 500_000_000L) panelHeight = count * lineHeight;
        lastFrame = now;
        panelHeight += (count * lineHeight - panelHeight) * (1 - (float)Math.exp(-22 * elapsed));
        if (visibility <= 0) return;
        int bottom = bottom(graphics.guiHeight());
        int top = bottom - Math.max(1, Math.round(panelHeight)) - 3;
        int right = (int)Math.ceil(width() / scale()) + 8;
        var pose = graphics.pose();
        pose.pushMatrix();
        pose.scale((float)scale());
        int background = alphaColor(0xff111a23, visibility * opacity() / 100f);
        int accent = VisualFeatures.color(7);
        int lower = bottom + 3;
        graphics.fill(4, top, right - 3, top + 1, background);
        graphics.fill(2, top + 1, right - 1, top + 3, background);
        graphics.fill(1, top + 3, right, lower - 3, background);
        graphics.fill(2, lower - 3, right - 1, lower - 1, background);
        graphics.fill(4, lower - 1, right - 3, lower, background);
        if (lower - top > 9) {
            graphics.fill(2, top + 4, 3, lower - 4, alphaColor(accent, visibility * .75f));
        }
        pose.popMatrix();
        graphics.nextStratum();
    }
    private CustomChat() {}
}
