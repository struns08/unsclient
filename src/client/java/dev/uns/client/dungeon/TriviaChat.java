// Trivia matching adapted from Skyblocker (LGPL-3.0-or-later); see THIRD_PARTY_NOTICES.md.
package dev.uns.client.dungeon;

import java.util.List;
import java.util.regex.Pattern;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;

/** Side-effect-free Trivia chat rewrite. Never re-injects a received message. */
public final class TriviaChat {
    public static final Pattern PATTERN=Pattern.compile("^ +(?:([A-Za-z,' ]*\\?)| ([ⓐⓑⓒ]) ([a-zA-Z0-9 ]+))|(\\[STATUE] Oruo the Omniscient: (\\w+ answered Question #\\d correctly!|I bestow upon you all the power of a hundred years!|Yikes))$");

    public static Component recolorChoice(Component original,List<String> solutions) {
        var match=PATTERN.matcher(ChatFormatting.stripFormatting(original.getString()));
        if(!match.matches() || match.group(3)==null || solutions.isEmpty() || solutions.contains(match.group(3))) return original;
        return Component.literal("     ")
            .append(Component.literal(match.group(2)+" ").withStyle(ChatFormatting.GOLD))
            .append(Component.literal(match.group(3)).withStyle(ChatFormatting.RED));
    }
    private TriviaChat() {}
}
