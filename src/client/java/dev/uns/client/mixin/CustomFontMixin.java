package dev.uns.client.mixin;

import dev.uns.client.CustomChat;
import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.network.chat.Style;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(Font.class)
abstract class CustomFontMixin {
    @ModifyVariable(method = "getGlyphSource", at = @At("HEAD"), argsOnly = true)
    private FontDescription uns$font(FontDescription face) {
        if (Style.EMPTY.getFont().equals(face) && (CustomChat.globalFont() || CustomChat.hotbarFont()
                || (CustomChat.enabled() && CustomChat.open()))) {
            return CustomChat.face();
        }
        return face;
    }
}
