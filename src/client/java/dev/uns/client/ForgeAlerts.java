package dev.uns.client;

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
    private static long nextScanAt;
    private static java.util.UUID profile;
    private static boolean missingData;
    private static String lobby="";
    private static boolean lobbyReminderPending;
    private static java.util.Set<String> previousReady=java.util.Set.of();
    private ForgeAlerts() {}

    static void init() {
        net.fabricmc.fabric.api.client.screen.v1.ScreenEvents.AFTER_INIT.register((client,screen,w,h)->{
            if(!(screen instanceof net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?>)
                    || !SkyblockContext.onSkyblock(client)) return;
            String title=screen.getTitle().getString().replaceAll("§.","").strip();
            if(title.equals("The Forge") || title.equals("Forge")) markSynced();
        });
    }
    private static String syncKey() {
        var id=tech.thatgravyboat.skyblockapi.api.profile.profile.ProfileAPI.INSTANCE.getProfileUuid();
        return id==null?null:"forgeDataSynced."+id;
    }
    private static void markSynced() {
        String key=syncKey();
        if(key!=null && !UnsClient.STATS.flag(key,false)) {
            UnsClient.STATS.setFlag(key,true);UnsClient.STATS.save();
        }
        missingData=false;
    }
    static boolean hasSyncedData() {
        String key=syncKey();
        return !tech.thatgravyboat.skyblockapi.api.profile.items.forge.ForgeAPI.INSTANCE.getForgeSlots().isEmpty()
            || key!=null && UnsClient.STATS.flag(key,false);
    }
    static int ignoreWarning() {
        UnsClient.STATS.setTextOption("forgeWarningIgnoreUntil",Long.toString(System.currentTimeMillis()+30*60_000L));
        UnsClient.STATS.save();
        var player=Minecraft.getInstance().player;
        if(player!=null) player.sendSystemMessage(ChatMessages.message("Forge data warning hidden for 30 minutes."));
        return 1;
    }
    static void renderWarning(net.minecraft.client.gui.GuiGraphicsExtractor g,net.minecraft.client.DeltaTracker delta) {
        var client=Minecraft.getInstance();
        if(!missingData || !UnsClient.STATS.flag("forgeAlerts",false) || client.player==null
                || client.gui.screen()!=null || !SkyblockContext.onSkyblock(client)) return;
        try {
            if(System.currentTimeMillis()<Long.parseLong(UnsClient.STATS.textOption("forgeWarningIgnoreUntil","0"))) return;
        } catch(NumberFormatException ignored) {}
        var message=Component.literal("Missing forge data! ")
            .append(Component.literal("Open the Forge").withStyle(ChatFormatting.BOLD))
            .append(Component.literal(" to sync! (/uns ignore forge)"));
        var lines=client.font.split(message,Math.max(1,Math.min(360,g.guiWidth()-16)));
        int y=g.guiHeight()-8-lines.size()*client.font.lineHeight;
        for(var line:lines) {
            g.text(client.font,line,g.guiWidth()-8-client.font.width(line),y,0xffff5555,false);
            y+=client.font.lineHeight;
        }
    }

    static void reset() {
        nextReminderAt=nextScanAt=0;previousReady=java.util.Set.of();profile=null;missingData=false;
        lobby="";lobbyReminderPending=false;ForgeNotifications.clear();
    }
    static void connectionChanged() {nextScanAt=0;missingData=false;ForgeNotifications.clear();}

    static void tick(Minecraft client) {
        if(!UnsClient.STATS.flag("forgeAlerts",false)) {reset();return;}
        if(client.player==null || !SkyblockContext.onSkyblock(client)) {missingData=false;return;}
        var currentProfile=tech.thatgravyboat.skyblockapi.api.profile.profile.ProfileAPI.INSTANCE.getProfileUuid();
        if(currentProfile==null) {missingData=false;return;}
        if(!java.util.Objects.equals(profile,currentProfile)) {reset();profile=currentProfile;}
        long now=System.currentTimeMillis();
        String server=tech.thatgravyboat.skyblockapi.api.location.LocationAPI.INSTANCE.getServerId();
        if(server!=null && !server.isBlank() && !server.equals(lobby)) {
            if(!lobby.isEmpty() && UnsClient.STATS.flag("forgeReminderResendLobby",true)) lobbyReminderPending=true;
            lobby=server;nextScanAt=now+1500;return; // Let profile/Forge data settle after a transfer.
        }
        if(now<nextScanAt) return;
        nextScanAt=now+1000;
        Map<String,Integer> ready=new java.util.LinkedHashMap<>();
        Map<String,net.minecraft.world.item.ItemStack> icons=new HashMap<>();
        java.util.Set<String> newlyReadyNames=new java.util.HashSet<>();
        java.util.Set<String> readyKeys=new java.util.HashSet<>();
        var forge=tech.thatgravyboat.skyblockapi.api.profile.items.forge.ForgeAPI.INSTANCE.getForgeSlots();
        if(!forge.isEmpty()) markSynced();
        String syncPreference=syncKey();
        missingData=forge.isEmpty() && syncPreference!=null && !UnsClient.STATS.flag(syncPreference,false);
        for(var entry:forge.entrySet()) {
            var slot=entry.getValue();
            if(slot.getExpiryTime().toEpochMilliseconds()>now) continue;
            String name=forgeItemName(slot),key=entry.getKey()+"|"+slot.getExpiryTime();
            ready.merge(name,1,Integer::sum);icons.put(name,forgeItemStack(slot));
            readyKeys.add(key);
            if(!previousReady.contains(key)) newlyReadyNames.add(name);
        }
        // Unsynced profiles can still report ready slots through the tab widget.
        if(forge.isEmpty()) {
        Map<Integer,String> current=new HashMap<>();
        for(String line:SkyblockContext.tabLines(client)) {
            Matcher match=SLOT.matcher(line.strip());
            if(!match.matches()) continue;
            try {
                int slot=Integer.parseInt(match.group(1));
                if(slot>=1 && slot<=7) current.put(slot,match.group(2).strip());
            } catch(NumberFormatException ignored) {}
        }
        for(var entry:current.entrySet().stream().sorted(Map.Entry.comparingByKey()).toList()) {
            String status=entry.getValue();
            if(!isReady(status)) continue;
            String name=itemName(status);
            ready.merge(name,1,Integer::sum);
            String key=entry.getKey()+"|"+status;
            readyKeys.add(key);
            if(!previousReady.contains(key)) newlyReadyNames.add(name);
        }
        }
        ForgeNotifications.retain(ready);
        if(UnsClient.STATS.flag("forgeReminderBusy",false)&&isBusy(client)) return;
        previousReady=java.util.Set.copyOf(readyKeys);
        if(ready.isEmpty()) {nextReminderAt=0;lobbyReminderPending=false;return;}
        if(!UnsClient.STATS.flag("forgeReminderResendLobby",true)) lobbyReminderPending=false;
        boolean periodic=now>=nextReminderAt;
        if(!periodic && newlyReadyNames.isEmpty() && !lobbyReminderPending) return;
        boolean notifyAll=lobbyReminderPending || (periodic && newlyReadyNames.isEmpty());
        for(var item:ready.entrySet()) if(notifyAll || newlyReadyNames.contains(item.getKey()))
            ForgeNotifications.show(item.getKey(),item.getValue(),icons.getOrDefault(item.getKey(),net.minecraft.world.item.ItemStack.EMPTY));
        List<String> summary=ready.entrySet().stream().map(e->e.getValue()+"x "+e.getKey()).toList();
        var message=ChatMessages.prefix().append(Component.literal("Forge slots ready: ").withStyle(ChatFormatting.WHITE))
            .append(Component.literal(String.join(", ",summary)).withStyle(ChatFormatting.GRAY));
        int action=UnsClient.STATS.option("forgeReminderAction",0,3);
        if(action!=1) message.append(clickAction("Click to warp","/warp forge"));
        if(action!=0) message.append(clickAction("Click to call Fred","/call fred"));
        if(UnsClient.STATS.flag("forgeReminderChat",true)) {
            client.player.sendSystemMessage(Component.literal(" ").withStyle(ChatFormatting.GOLD));
            client.player.sendSystemMessage(message);
            client.player.sendSystemMessage(Component.literal(" ").withStyle(ChatFormatting.GOLD));
        }
        lobbyReminderPending=false;
        nextReminderAt=now+UnsClient.STATS.option("forgeReminderDelay",1,30)*60_000L;
    }

    private static String forgeItemName(tech.thatgravyboat.skyblockapi.api.profile.items.forge.ForgeSlot slot) {
        var stack=forgeItemStack(slot);
        return stack.isEmpty()?"Forge item":stack.getHoverName().getString();
    }
    static net.minecraft.world.item.ItemStack forgeItemStack(tech.thatgravyboat.skyblockapi.api.profile.items.forge.ForgeSlot slot) {
        try {
            // SkyBlockId is a Kotlin value class, so its JVM accessor is mangled.
            String wrapped=(String)slot.getClass().getMethod("getSkyBlockId-EnzYQXU").invoke(slot);
            String id=(String)tech.thatgravyboat.skyblockapi.api.remote.api.SkyBlockId.class
                .getMethod("getSkyblockId-impl",String.class).invoke(null,wrapped);
            var stack=tech.thatgravyboat.skyblockapi.api.repo.apis.SkyBlockItemsRepo.INSTANCE.getItemStackOrDefault(id);
            return stack;
        } catch(ReflectiveOperationException ex) {return net.minecraft.world.item.ItemStack.EMPTY;}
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
