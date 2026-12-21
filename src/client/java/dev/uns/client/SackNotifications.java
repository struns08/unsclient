package dev.uns.client;

import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.Style;

/** Reads item gains from the hover text of the server's sack summary. */
final class SackNotifications {
    private static final String DEFAULT_ITEMS="Glossy Gemstone";
    private static final Pattern SUMMARY=Pattern.compile(
        "^\\[Sacks] (?:(?:\\+[\\d.,]+) items?,?)?\\s*(?:(?:-[\\d.,]+) items?)?\\.\\s*\\(.*");
    private static final Pattern GAIN=Pattern.compile("^\\s*\\+([\\d,]+)\\s+(.+?)\\s+\\(.*$");

    static void chat(Component message) {
        Minecraft client=Minecraft.getInstance();
        if(!UnsClient.STATS.flag("sackNotifications",true) || client.player==null
                || !SkyblockContext.onSkyblock(client)) return;
        String raw=clean(message.getString());
        if(ActualGameChat.isPlayerMessage(raw) || !SUMMARY.matcher(raw).matches()) return;
        List<String> selected=selectedItems();
        if(selected.isEmpty()) return;
        List<Component> gains=new ArrayList<>();
        Set<String> seenHover=new HashSet<>();
        message.visit((style,part)->{
            if(style.getHoverEvent() instanceof HoverEvent.ShowText hover) {
                String contents=hover.value().getString().replaceAll("§.","");
                if(seenHover.add(contents)) collect(contents,selected,gains);
            }
            return java.util.Optional.empty();
        },Style.EMPTY);
        if(gains.isEmpty()) return;
        var output=ChatMessages.prefix().append(Component.literal("Sack Notification: ").withStyle(ChatFormatting.GRAY));
        for(int i=0;i<gains.size();i++) {
            if(i>0) output.append(Component.literal(", ").withStyle(ChatFormatting.GRAY));
            output.append(gains.get(i));
        }
        client.player.sendSystemMessage(output);
    }

    private static void collect(String contents,List<String> selected,List<Component> gains) {
        for(String line:contents.split("\\R")) {
            var match=GAIN.matcher(line);
            if(!match.matches()) continue;
            String item=clean(match.group(2));
            if(selected.stream().noneMatch(name->name.equalsIgnoreCase(item))) continue;
            try {
                long amount=Long.parseLong(match.group(1).replace(",",""));
                if(amount>0) gains.add(Component.literal(item+" x"+
                    NumberFormat.getIntegerInstance(Locale.US).format(amount)).withStyle(ChatFormatting.WHITE));
            } catch(NumberFormatException ignored) { }
        }
    }

    private static List<String> selectedItems() {
        List<String> result=new ArrayList<>();
        for(String item:UnsClient.STATS.textOption("sackNotificationItems",DEFAULT_ITEMS).split(",")) {
            String name=clean(item);
            if(!name.isEmpty()) result.add(name);
        }
        return result;
    }
    private static String clean(String value) { return value.replaceAll("§.","").strip(); }
    private SackNotifications() {}
}
