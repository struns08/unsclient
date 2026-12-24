package dev.uns.client.mixin;

import net.minecraft.client.gui.font.providers.TrueTypeGlyphProviderDefinition;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;

@Mixin(TrueTypeGlyphProviderDefinition.class)
abstract class SystemArialMixin {
    @Redirect(method = "load", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/server/packs/resources/ResourceManager;open(Lnet/minecraft/resources/Identifier;)Ljava/io/InputStream;"))
    private InputStream uns$openFont(ResourceManager manager, Identifier path) throws IOException {
        if (path.getNamespace().equals("uns") && path.getPath().equals("font/system-arial-bold.ttf")) {
            String windows = System.getenv("WINDIR");
            if (windows != null) {
                try {
                    return Files.newInputStream(Path.of(windows, "Fonts", "arialbd.ttf"));
                } catch (IOException | SecurityException unavailable) {
                    // Keep the font usable when Arial is unavailable.
                }
            }
            return manager.open(Identifier.fromNamespaceAndPath("uns", "font/spacegrotesk-bold.ttf"));
        }
        return manager.open(path);
    }
}
