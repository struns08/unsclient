package dev.uns.client;

import static dev.uns.client.CraftPanelLayout.*;

/** Standalone checks for both checklist modes and the vanilla inventory/book breakpoints. */
final class CraftPanelLayoutTest {
    private static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }

    private static Area inventory(int w, int h, boolean book) {
        int left = (w - 176) / 2;
        int right = left + 176;
        if (book) {
            left = (w - 147) / 2 - (w < 379 ? 0 : 86) - 30;
            if (w >= 379) right = 177 + (w - 376) / 2 + 176;
        }
        return new Area(left, (h - 166) / 2, right, (h - 166) / 2 + 166);
    }

    public static void main(String[] args) {
        Area closed = inventory(960, 540, false), open = inventory(960, 540, true);
        var normal = fit(960, 540, 20, false, 1, -1, -1, closed, false);
        var compact = fit(960, 540, 20, true, 1, -1, -1, closed, false);
        check(normal.rows() == 8 && compact.rows() == 12, "visible rows");
        check(normal.width() > 220 && normal.height() > 200, "larger default size");
        check(normal.maxScroll(20) == 12 && compact.maxScroll(20) == 8, "last page");
        check(normal.overRows(0, TOP) && !normal.overRows(0, TOP - 1)
            && !normal.overRows(0, TOP + 8 * 26), "scroll hit area");
        var moved = fit(960, 540, 20, false, 1, -1, -1, open, true);
        check(normal.x() + normal.width() == closed.left() - 8 && moved.x() == open.right() + 8, "swap sides");
        var preferred = fit(960, 540, 20, false, 1, .2f, .3f, closed, false);
        var temporary = fit(960, 540, 20, false, 1, .2f, .3f, open, true);
        check(temporary.x() == open.right() + 8 && temporary.y() == preferred.y(), "shift saved position horizontally");
        check(fit(1280, 720, 20, false, 1, 0, .3f, inventory(1280, 720, true), true).x()
            == inventory(1280, 720, true).right() + 8, "move even a clear left-side position");
        check(preferred.equals(fit(960, 540, 20, false, 1, .2f, .3f, closed, false)), "restore on close");
        check(fit(960, 540, 20, false, 1, 1, 0, closed, false).equals(
                fit(960, 540, 20, false, 1, 1, 0, open, true)), "leave non-overlapping custom position alone");

        for (int w : new int[]{320, 378, 379, 396, 425, 480, 512, 640, 854, 960, 1280, 1920}) {
            for (int h : new int[]{240, 270, 360, 480, 720, 1080}) {
                var area = inventory(w, h, true);
                for (float scale : new float[]{.5f, 1, 1.5f, 2}) {
                    for (float saved : new float[]{-1, 0, .5f, 1}) {
                        for (boolean small : new boolean[]{false, true}) {
                            var p = fit(w, h, 24, small, scale, saved, saved, area, true);
                            check(p.width() > 0 && p.height() > 0 && p.x() >= 0 && p.y() >= 0
                                && p.x() + p.width() <= w && p.y() + p.height() <= h, "on-screen " + p);
                            check(p.x() >= area.right() + 8
                                || (w - area.right() - 16 < 76 && p.y() + p.height() <= area.top()), "wrong side " + p);
                        }
                    }
                }
            }
        }
        System.out.println("Craft panel checks passed");
    }
}
