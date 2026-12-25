package dev.uns.client;

/** The HUD editor stores the preferred position. Docking around the recipe book is temporary. */
record CraftPanelLayout(int x, int y, int width, int height, int contentWidth, int rows, int rowHeight) {
    static final int TOP = 59, FOOT = 18, MAX_ROWS = 12;
    private static final int WIDTH = 244, MIN_WIDTH = 174, GAP = 8;

    record Area(int left, int top, int right, int bottom) {}

    int contentHeight() { return TOP + rows * rowHeight + FOOT; }
    int maxScroll(int count) { return Math.max(0, count - rows); }
    boolean overRows(float mx, float my) {
        return mx >= 0 && mx < contentWidth && my >= TOP && my < TOP + rows * rowHeight;
    }

    static CraftPanelLayout fit(int w, int h, int count, boolean compact, float scale,
                                float savedX, float savedY, Area container, boolean bookOpen) {
        int row = compact ? 18 : 26;
        int rows = Math.clamp(count, 3, compact ? MAX_ROWS : 8);
        int availableH = Math.max(1, h - 2 * GAP);
        int availableW = Math.max(1, w - 2 * GAP);
        boolean custom = savedX >= 0 && savedY >= 0;
        int left = Math.max(0, container.left - 2 * GAP);
        int right = Math.max(0, w - container.right - 2 * GAP);
        boolean above = false;

        if (custom) {
            var preferred = size(availableW, availableH, rows, row, scale, savedX, savedY);
            if (!bookOpen || preferred.x >= container.right + GAP) return preferred;
        }

        // The open book occupies the left side. Use the top only if the right strip is too narrow.
        boolean dockRight = bookOpen || (left < 96 && right > left);
        int side = dockRight ? right : left;
        if (side < 76 && container.top - 2 * GAP > side * .7f) {
            above = true;
            availableH = Math.max(1, container.top - 2 * GAP);
            rows = Math.clamp((availableH * 2 - TOP - FOOT) / row, 1, rows);
        } else {
            availableW = Math.max(1, side);
        }
        var b = size(availableW, availableH, rows, row, scale, .5f, custom ? savedY : .5f);
        int x = above ? b.x : dockRight ? container.right + GAP : container.left - GAP - b.width;
        return new CraftPanelLayout(Math.max(0, x), b.y, b.width, b.height, b.contentWidth, rows, row);
    }

    private static CraftPanelLayout size(int availableW, int availableH, int rows, int row,
                                         float scale, float x, float y) {
        int contentHeight = TOP + FOOT + rows * row;
        scale = Math.min(scale, availableH / (float) contentHeight);
        int contentWidth = Math.clamp(Math.round(availableW / scale), MIN_WIDTH, WIDTH);
        scale = Math.min(scale, availableW / (float) contentWidth);
        int width = Math.max(1, Math.round(contentWidth * scale));
        int height = Math.max(1, Math.round(contentHeight * scale));
        return new CraftPanelLayout(GAP + Math.round((availableW - width) * x),
            GAP + Math.round((availableH - height) * y), width, height, contentWidth, rows, row);
    }
}
