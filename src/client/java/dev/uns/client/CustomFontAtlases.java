package dev.uns.client;

import com.mojang.renderpearl.api.textures.GpuTextureView;

public final class CustomFontAtlases {
    public static boolean isCustom(String label) {
        return label != null && (label.startsWith("uns:arial_bold/") || label.startsWith("uns:custom_space_bold/"));
    }

    public static boolean isCustom(GpuTextureView view) {
        return view != null && isCustom(view.texture().getLabel());
    }

    private CustomFontAtlases() {}
}
