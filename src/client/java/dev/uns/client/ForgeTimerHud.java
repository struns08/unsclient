package dev.uns.client;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.util.*;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import tech.thatgravyboat.skyblockapi.api.profile.items.forge.ForgeAPI;
import tech.thatgravyboat.skyblockapi.api.profile.profile.ProfileAPI;

/** HUD and chat views of the same profile-local Forge API used by Forge Reminder. */
final class ForgeTimerHud {
    private record Slot(int number,ItemStack stack,long expires) {}
    private static final int WIDTH=260,ROW=22;
    private static final DashboardTexture TEXTURE=new DashboardTexture("forge_timer");
    private static final SmoothCanvas CANVAS=new SmoothCanvas();
    private static List<Slot> slots=List.of();
    private static UUID profile;
    private static long nextScan;
    private static String textureKey="";

    private static void refresh(boolean force) {
        UUID current=ProfileAPI.INSTANCE.getProfileUuid();
        long now=System.currentTimeMillis();
        if(!Objects.equals(profile,current)) {profile=current;slots=List.of();nextScan=0;}
        if(!force && now<nextScan) return;
        nextScan=now+1000;
        List<Slot> result=new ArrayList<>();
        for(var entry:ForgeAPI.INSTANCE.getForgeSlots().entrySet()) {
            ItemStack stack=ForgeAlerts.forgeItemStack(entry.getValue());
            if(stack.isEmpty()) stack=new ItemStack(Items.FURNACE);
            result.add(new Slot(entry.getKey(),stack.copy(),entry.getValue().getExpiryTime().toEpochMilliseconds()));
        }
        result.sort(Comparator.comparingInt(Slot::number));
        slots=List.copyOf(result);
    }
    private static List<Slot> visible() {
        refresh(false);
        long now=System.currentTimeMillis();
        return UnsClient.STATS.flag("forgeTimerShowReady",true)?slots:slots.stream().filter(s->s.expires()>now).toList();
    }
    static String time(long expires,long now) {
        long seconds=expires<=now?0:1+(expires-now-1)/1000;
        if(seconds==0) return "Ready!";
        long days=seconds/86400,hours=seconds/3600%24,minutes=seconds/60%60;
        return (days>0?days+"d ":"")+(hours>0||days>0?hours+"h ":"")
            +(minutes>0||hours>0||days>0?minutes+"m ":"")+seconds%60+"s";
    }
    static int sendList() {
        var client=Minecraft.getInstance();
        if(client.player==null) return 1;
        if(!SkyblockContext.onSkyblock(client)) {
            client.player.sendSystemMessage(ChatMessages.message("Join SkyBlock to view your Forge."));return 1;
        }
        refresh(true);
        if(slots.isEmpty()) {
            client.player.sendSystemMessage(ChatMessages.message(ForgeAlerts.hasSyncedData()
                ?"No active Forge items.":"Missing forge data! Open the Forge to sync!"));return 1;
        }
        client.player.sendSystemMessage(ChatMessages.message("Forge items (hover for local completion time):"));
        long now=System.currentTimeMillis();
        var format=DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM).withLocale(Locale.getDefault()).withZone(ZoneId.systemDefault());
        for(Slot slot:slots) {
            Component hover=Component.literal((slot.expires()<=now?"Completed: ":"Completes: ")
                +format.format(Instant.ofEpochMilli(slot.expires()))+"\n"+ZoneId.systemDefault().getId());
            var line=Component.literal(" • ").withStyle(ChatFormatting.GRAY)
                .append(slot.stack().getHoverName().copy())
                .append(Component.literal(" — "+time(slot.expires(),now)).withStyle(slot.expires()<=now?ChatFormatting.GREEN:ChatFormatting.GOLD));
            client.player.sendSystemMessage(line.withStyle(s->s.withHoverEvent(new HoverEvent.ShowText(hover))));
        }
        return 1;
    }
    private static int height(int count) {return 29+Math.max(1,count)*ROW;}
    static HudLayout.Bounds bounds(int w,int h) {return HudLayout.bounds(17,w,h,WIDTH,height(2));}
    static void render(GuiGraphicsExtractor g,net.minecraft.client.DeltaTracker delta) {
        var client=Minecraft.getInstance();
        if(!UnsClient.STATS.flag("forgeTimerHud",false) || client.player==null || client.gui.screen()!=null
                || !SkyblockContext.onSkyblock(client)) return;
        List<Slot> rows=visible();draw(g,HudLayout.bounds(17,g.guiWidth(),g.guiHeight(),WIDTH,height(rows.size())),rows);
    }
    static void renderPreview(GuiGraphicsExtractor g,HudLayout.Bounds bounds) {
        draw(g,bounds,List.of(new Slot(1,new ItemStack(Items.IRON_INGOT),System.currentTimeMillis()+3_600_000),
            new Slot(2,new ItemStack(Items.DIAMOND),0)));
    }
    static void closePreview() {TEXTURE.close();textureKey="";}
    private static void draw(GuiGraphicsExtractor g,HudLayout.Bounds bounds,List<Slot> rows) {
        HudStyle.use(50);Ui.theme(UnsClient.STATS.option("uiTheme",Ui.DEFAULT_THEME,Ui.THEMES.length));
        int h=height(rows.size()),accent=Ui.ACCENT;
        if(UnsClient.STATS.flag("forgeTimerBackground",true)) {
            String key=h+"|"+HudStyle.token(accent);
            if(!textureKey.equals(key)) {
                TEXTURE.resize(WIDTH*2,h*2);CANVAS.begin(TEXTURE.pixels(),WIDTH*2,h*2,2);
                HudStyle.panel(CANVAS,WIDTH,h,accent,"anvil");CANVAS.end();TEXTURE.upload();textureKey=key;
            }
            TEXTURE.draw(g,bounds.x(),bounds.y(),bounds.width(),bounds.height());
        }
        var pose=g.pose();pose.pushMatrix();pose.translate(bounds.x(),bounds.y());pose.scale(bounds.width()/(float)WIDTH,bounds.height()/(float)h);
        var font=Minecraft.getInstance().font;
        HudFont.draw(g,font,HudFont.bold("FORGE TIMER"),HudStyle.TITLE_X,9,accent,false);
        long now=System.currentTimeMillis();
        for(int i=0;i<rows.size();i++) {
            Slot row=rows.get(i);int y=28+i*ROW;
            g.item(row.stack(),8,y);
            Component time=HudFont.text(time(row.expires(),now));int tw=font.width(time);
            HudFont.draw(g,font,HudFont.fit(row.stack().getHoverName().getString(),WIDTH-44-tw),29,y+4,HudStyle.LABEL,false);
            HudFont.draw(g,font,time,WIDTH-9-tw,y+4,row.expires()<=now?0xff55ff55:HudStyle.GOLD,false);
        }
        if(rows.isEmpty()) HudFont.draw(g,font,HudFont.text(ForgeAlerts.hasSyncedData()?"No active Forge items.":"Open the Forge to sync."),9,33,HudStyle.MUTED,false);
        pose.popMatrix();
    }
    private ForgeTimerHud() {}
}
