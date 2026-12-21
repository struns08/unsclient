package dev.uns.client;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;

/** Repeating Forge-ready reminder, adapted from SkyOcean's configurable reminder flow. */
final class ForgeAlerts {
    private static final Pattern SLOT=Pattern.compile("^(?:\\d{1,2}[.:)]?\\s+)?\\[(\\d+)]\\s*(.*)$");
    private static long nextReminderAt;
    private static Map<Integer,String> previousStatuses=Map.of();
    private ForgeAlerts() {}

    static void reset() { nextReminderAt=0;previousStatuses=Map.of(); }

    static void tick(Minecraft client) {
        if(client.player==null || !SkyblockContext.onSkyblock(client) || !UnsClient.STATS.flag("forgeAlerts",false)) {
            reset();return;
        }
        Map<Integer,String> current=new HashMap<>();
        for(String line:SkyblockContext.tabLines(client)) {
            Matcher match=SLOT.matcher(line.strip());
            if(!match.matches()) continue;
            try {
                int slot=Integer.parseInt(match.group(1));
                if(slot>=1 && slot<=7) current.put(slot,match.group(2).strip());
            } catch(NumberFormatException ignored) {}
        }
        if(current.isEmpty() || current.size()<previousStatuses.size()) return;
        previousStatuses=Map.copyOf(current);
        Map<String,Integer> ready=new java.util.LinkedHashMap<>();
        for(var entry:current.entrySet().stream().sorted(Map.Entry.comparingByKey()).toList()) {
            String status=entry.getValue();
            if(!isReady(status)) continue;
            String name=itemName(status);
            ready.merge(name,1,Integer::sum);
        }
        long now=System.currentTimeMillis();
        if(ready.isEmpty() || now<nextReminderAt || (UnsClient.STATS.flag("forgeReminderBusy",false)&&isBusy(client))) return;
        List<String> summary=ready.entrySet().stream().map(e->e.getValue()+"x "+e.getKey()).toList();
        var message=ChatMessages.prefix().append(Component.literal("Forge slots ready: ").withStyle(ChatFormatting.WHITE))
            .append(Component.literal(String.join(", ",summary)).withStyle(ChatFormatting.GRAY));
        int action=UnsClient.STATS.option("forgeReminderAction",0,3);
        if(action!=1) message.append(clickAction("Click to warp","/warp forge"));
        if(action!=0) message.append(clickAction("Click to call Fred","/call fred"));
        client.player.sendSystemMessage(message);
        nextReminderAt=now+UnsClient.STATS.option("forgeReminderDelay",1,30)*60_000L;
    }

    private static Component clickAction(String label,String command) {
        return Component.literal(" ["+label+"]").withStyle(style->style.withColor(ChatFormatting.GOLD)
            .withUnderlined(true).withClickEvent(new ClickEvent.RunCommand(command)));
    }
    private static boolean isReady(String raw) {
        String s=raw.strip().toLowerCase(java.util.Locale.ROOT);
        return s.equals("ready") || s.equals("ready!") || s.contains(": ready") || s.endsWith("ready!");
    }
    private static String itemName(String raw) {
        int end=raw.toLowerCase(java.util.Locale.ROOT).lastIndexOf(": ready");
        return end<0?raw.strip():raw.substring(0,end).strip();
    }
    private static boolean isBusy(Minecraft client) {
        String area=SkyblockContext.area(client).toLowerCase(java.util.Locale.ROOT);
        for(String name:new String[]{"dungeon hub","mineshaft","kuudra","dark auction","rift","safari"})
            if(area.contains(name)) return true;
        return false;
    }
}
