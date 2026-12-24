package dev.uns.client;

import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;

public final class CustomFontAtlases {
    public static final RenderPipeline SMOOTH_TEXT = RenderPipeline.builder(RenderPipelines.GUI_TEXT_SNIPPET)
        .withLocation(Identifier.fromNamespaceAndPath("uns", "pipeline/smooth_text"))
        .withFragmentShader(Identifier.fromNamespaceAndPath("uns", "core/smooth_text"))
        .build();

    // GlyphStitcher uses <font ID>/<page>. GPU labels are absent outside debug mode.
    public static boolean isCustom(Identifier atlas) {
        if (!atlas.getNamespace().equals("uns")) return false;
        String path = atlas.getPath();
        int page = path.lastIndexOf('/');
        if (page < 0) return false;
        return switch (path.substring(0, page)) {
            case "arial_bold", "custom_space_bold", "lexend_semibold",
                 "hud", "hud_bold", "hud_sharp", "hud_bold_sharp" -> true;
            default -> false;
        };
    }

    private CustomFontAtlases() {}
}
