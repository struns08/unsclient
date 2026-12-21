package dev.uns.client;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

/** Shared styling for all player facing Uns chat messages. */
final class ChatMessages {
    private ChatMessages() {}

    static MutableComponent prefix() {
        return Component.empty().append(Component.literal("[UNS] ").withStyle(ChatFormatting.DARK_PURPLE,ChatFormatting.BOLD));
    }

    static MutableComponent updaterPrefix() {
        return Component.empty().append(Component.literal("[UNS Updater] ").withStyle(ChatFormatting.DARK_PURPLE,ChatFormatting.BOLD));
    }

    static MutableComponent message(String text) {
        return prefix().append(Component.literal(text).withStyle(ChatFormatting.WHITE));
    }

    static MutableComponent divider() {
        return Component.literal(" ").withStyle(ChatFormatting.DARK_GRAY);
    }
}
