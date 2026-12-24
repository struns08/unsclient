package dev.uns.client;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/** Configurable center-screen notice for a completed SkyBlock commission. */
final class CompletedCommission {
    private static long shownAt;
    private static final long DURATION_MS = 3_000;

    static void trigger() {
        if (!UnsClient.STATS.flag("completedCommission", false)) return;
        shownAt = System.currentTimeMillis();
        if (UnsClient.STATS.flag("completedCommissionSound", false))
            AbilityReady.playSound(UnsClient.STATS.option("completedCommissionSoundType", 2, AbilityReady.SOUNDS.length));
    }

    static boolean titleVisible() {
        Minecraft client=Minecraft.getInstance();
        long elapsed=System.currentTimeMillis()-shownAt;
        return shownAt!=0 && elapsed<DURATION_MS && UnsClient.STATS.flag("completedCommission",false)
            && !UnsClient.STATS.textOption("completedCommissionText","COMMISSION COMPLETE!").strip().isEmpty()
            && client.player!=null && client.gui.screen()==null && SkyblockContext.onSkyblock(client);
    }

    static void render(GuiGraphicsExtractor g, DeltaTracker delta) {
        HudStyle.use(32);
        long elapsed = System.currentTimeMillis() - shownAt;
        Minecraft client = Minecraft.getInstance();
        if (!UnsClient.STATS.flag("completedCommission", false) || shownAt == 0 || elapsed >= DURATION_MS
            || client.player == null || client.gui.screen() != null || !SkyblockContext.onSkyblock(client)) return;
        String text = UnsClient.STATS.textOption("completedCommissionText", "COMMISSION COMPLETE!").strip();
        if (text.isEmpty()) return;
        var title = HudFont.text(text);
        float scale = 2.2f * (1f + .25f * UnsClient.STATS.option("completedCommissionScale", 0, 9));
        scale = Math.min(scale, (g.guiWidth() - 24f) / Math.max(1, client.font.width(title)));
        float fade = Math.min(1f, Math.min(elapsed / 140f, (DURATION_MS - elapsed) / 400f));
        int color = VisualFeatures.color(UnsClient.STATS.option("completedCommissionColor", 1, VisualFeatures.PALETTE.length));
        int alpha = Math.max(0, Math.min(255, Math.round(255 * fade)));
        var pose = g.pose();
        pose.pushMatrix();
        pose.translate(g.guiWidth() / 2f, g.guiHeight() * .37f);
        pose.scale(scale, scale);
        int x = -client.font.width(title) / 2;
        HudFont.draw(g,client.font, title, x + 1, 1, (alpha << 24) | 0x211810, false);
        HudFont.draw(g,client.font, title, x, 0, (alpha << 24) | (color & 0xffffff), true);
        pose.popMatrix();
    }

    private CompletedCommission() {}
}
