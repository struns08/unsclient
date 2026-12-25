package dev.uns.client;

import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelExtractionEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Poslednja predjena tacka i dve sledece, na originalnim blokovima. */
public final class RedSandMarkers {
    private static final int[] COLORS = {0xFF55FF77, 0xFFFFD94D, 0xFFFF514E};
    private static final GizmoStyle[] STYLES = {
        plate(COLORS[0]), plate(COLORS[1]), plate(COLORS[2])
    };

    private RedSandMarkers() {}

    private static GizmoStyle plate(int color) {
        return GizmoStyle.strokeAndFill(color, 2.0F, (color & 0x00FFFFFF) | 0x55000000);
    }

    public static void register() {
        LevelExtractionEvents.END_EXTRACTION.register(context -> draw(null));
        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("uns", "red_sand_points"),
                (graphics, delta) -> draw(graphics));
    }

    private record Label(float x, float y, int number, int color) {}

    // Svet i HUD koriste isti izbor tacaka. Samo HUD projektuje u koordinate ekrana.
    private static void draw(GuiGraphicsExtractor graphics) {
        Minecraft mc = Minecraft.getInstance();
        var route = RedSandFarmer.route;
        if (!RedSandFarmer.enabled() || mc.player == null || route.waypointCount() == 0 || mc.gui.hud.isHidden()) return;

        int first = RedSandFarmer.displayedSegment(mc.player.getX(), mc.player.getZ());
        Label[] labels = graphics == null ? null : new Label[3];
        for (int slot = 0; slot < Math.min(3, route.waypointCount()); slot++) {
            int index = (first + slot) % route.waypointCount();
            var p = route.point(index);
            int x = Mth.floor(p.x()), z = Mth.floor(p.z());
            double y = Double.isNaN(p.y()) ? mc.player.getY() : p.y();
            if (graphics == null) {
                Gizmos.cuboid(new AABB(x + 0.05, y + 0.005, z + 0.05, x + 0.95, y + 0.05, z + 0.95),
                        STYLES[slot]);
                continue;
            }

            Vec3 anchor = new Vec3(x + 0.5, y + 0.65, z + 0.5);
            var camera = mc.gameRenderer.mainCamera();
            Vec3 relative = anchor.subtract(camera.position());
            if (relative.lengthSqr() > 64 * 64 || relative.toVector3f().dot(camera.forwardVector()) <= 0.05) continue;
            Vec3 screen = mc.gameRenderer.projectPointToScreen(anchor);
            labels[slot] = new Label((float) ((1 + screen.x) * graphics.guiWidth() / 2),
                    (float) ((1 - screen.y) * graphics.guiHeight() / 2), index + 1, COLORS[slot]);
        }
        if (graphics == null) return;

        if (labels[1] != null) {
            line(graphics, graphics.guiWidth() / 2f, graphics.guiHeight() / 2f, COLORS[0], labels[1]);
            if (labels[2] != null) line(graphics, labels[1].x, labels[1].y, COLORS[1], labels[2]);
        }
        for (Label label : labels) {
            if (label == null || label.x < 0 || label.y < 0
                    || label.x > graphics.guiWidth() || label.y > graphics.guiHeight()) continue;
            int sx = Math.round(label.x), sy = Math.round(label.y);
            var number = Component.literal(Integer.toString(label.number));
            int half = mc.font.width(number) / 2 + 3;
            graphics.fill(sx - half, sy - 6, sx + half + 1, sy + 7, 0xE0111822);
            graphics.centeredText(mc.font, number, sx, sy - 4, label.color);
        }
    }

    private static void line(GuiGraphicsExtractor graphics, float x, float y, int color, Label end) {
        float dx = end.x - x, dy = end.y - y;
        float length = (float) Math.hypot(dx, dy);
        if (length < 1 || !Float.isFinite(length)) return;
        // Lokalna Y osa pravougaonika prati smer linije.
        var pose = graphics.pose();
        pose.pushMatrix();
        try {
            pose.translate(x, y).rotate((float) Math.atan2(-dx, dy)).scale(1, length);
            graphics.fillGradient(-1, 0, 1, 1, color, end.color);
        } finally {
            pose.popMatrix();
        }
    }
}
