package com.ihanuat.client.controllers;

import net.minecraft.core.BlockPos;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

public final class HighlightController {

    private static final float[] DEFAULT_COLOR = {0f, 1f, 1f, 0.2f};

    private static final Map<BlockPos, float[]> highlightedBlocks = Collections.synchronizedMap(new LinkedHashMap<>());

    public static void highlight(BlockPos pos) {
        highlight(pos, DEFAULT_COLOR[0], DEFAULT_COLOR[1], DEFAULT_COLOR[2], DEFAULT_COLOR[3]);
    }

    public static void highlight(int x, int y, int z) {
        highlight(new BlockPos(x, y, z));
    }

    public static void highlight(BlockPos pos, float r, float g, float b, float a) {
        highlightedBlocks.put(pos.immutable(), new float[]{r, g, b, a});
    }

    public static void highlight(int x, int y, int z, float r, float g, float b, float a) {
        highlight(new BlockPos(x, y, z), r, g, b, a);
    }

    public static void unhighlight(BlockPos pos) {
        highlightedBlocks.remove(pos);
    }

    public static void clear() {
        highlightedBlocks.clear();
    }

    public static Map<BlockPos, float[]> snapshot() {
        synchronized (highlightedBlocks) {
            return Map.copyOf(highlightedBlocks);
        }
    }
}