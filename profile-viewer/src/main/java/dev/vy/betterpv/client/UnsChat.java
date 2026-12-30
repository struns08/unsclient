package dev.vy.betterpv.client;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;

/** Player-facing integration prefix; API identities and diagnostics are unchanged. */
public final class UnsChat {
    public static MutableComponent prefix() {
        return Component.empty().append(Component.literal("[UNS] ").withStyle(ChatFormatting.DARK_PURPLE,ChatFormatting.BOLD));
    }
    public static MutableComponent message(String text,int color) {
        return prefix().append(Component.literal(text).setStyle(Style.EMPTY.withColor(color).withBold(false)));
    }
    private UnsChat() {}
}
