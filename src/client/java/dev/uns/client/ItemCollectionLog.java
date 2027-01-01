package dev.uns.client;

import java.text.NumberFormat;
import java.util.*;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import tech.thatgravyboat.skyblockapi.api.events.hypixel.SacksChangeEvent;
import tech.thatgravyboat.skyblockapi.api.repo.apis.SkyBlockItemsRepo;

/** Small background-free gain/loss list. Existing possessions never count as new pickups. */
final class ItemCollectionLog {
    static final int MODULE=106,HUD=34,WIDTH=250,LINE=13;
    private static final ItemChangeFeedState STATE=new ItemChangeFeedState();
    private static final Map<String,Component> NAMES=new HashMap<>();
    private static Object world;
    private static long baselineUntil,lastPoll;
    static boolean enabled() {return UnsClient.STATS.flag("itemCollectionLog",false);}
    static int seconds() {return 3+UnsClient.STATS.option("itemCollectionSeconds",2,6);}
    private static int maximum() {return 3+UnsClient.STATS.option("itemCollectionRows",3,8);}
    private static long now() {return System.nanoTime()/1_000_000L;}
    static HudLayout.Bounds bounds(int w,int h) {return HudLayout.bounds(HUD,w,h,WIDTH,LINE*maximum());}
    static void reset() {STATE.clear();NAMES.clear();world=null;baselineUntil=lastPoll=0;}
    static void tick(Minecraft mc) {
        if(!enabled() || mc.player==null || !SkyblockContext.onSkyblock(mc)) {if(world!=null)reset();return;}
        long now=now();
        if(now-lastPoll<100)return;
        lastPoll=now;
        if(world!=mc.level) {reset();world=mc.level;baselineUntil=now+3000;lastPoll=now;}
        Map<String,Long> counts=new HashMap<>();
        var inventory=mc.player.getInventory();
        for(int i=0;i<inventory.getContainerSize();i++) {
            if(i==8)continue; // SkyBlock menu/quiver slot.
            ItemStack item=inventory.getItem(i);
            if(item.isEmpty())continue;
            String id=SackValues.id(item);
            if(id.isBlank())continue;
            counts.merge(id,(long)item.getCount(),Long::sum);
            NAMES.put(id,item.getHoverName().copy());
        }
        // Initial slot sync isn't a pickup. Counting totals also ignores rearranged inventory slots.
        if(now<baselineUntil) STATE.baseline(counts);
        else STATE.inventory(counts,now);
        STATE.tick(now,seconds()*1000L,maximum(),UnsClient.STATS.flag("itemCollectionGains",true),UnsClient.STATS.flag("itemCollectionLosses",true));
        if(NAMES.size()>1024) {var retained=new HashSet<>(counts.keySet());for(var row:STATE.rows())retained.add(row.id());NAMES.keySet().retainAll(retained);}
    }
    static void sacks(SacksChangeEvent event) {
        var mc=Minecraft.getInstance();long now=now();
        if(!enabled() || world==null || world!=mc.level || now<baselineUntil)return;
        for(var item:event.getChangedItems())STATE.change(item.getItem(),item.getDiff(),now);
    }
    static void render(GuiGraphicsExtractor g,DeltaTracker delta) {
        var mc=Minecraft.getInstance();
        if(!enabled() || mc.player==null || mc.gui.screen()!=null || !SkyblockContext.onSkyblock(mc))return;
        draw(g,bounds(g.guiWidth(),g.guiHeight()),STATE.rows(),now(),false);
    }
    static void renderPreview(GuiGraphicsExtractor g,HudLayout.Bounds b) {
        long t=now();
        NAMES.putIfAbsent("preview.mithril",Component.literal("Enchanted Mithril").withStyle(ChatFormatting.GREEN));
        NAMES.putIfAbsent("preview.jewel",Component.literal("Glacite Jewel").withStyle(ChatFormatting.BLUE));
        NAMES.putIfAbsent("preview.coal",Component.literal("Coal").withStyle(ChatFormatting.WHITE));
        draw(g,b,List.of(new ItemChangeFeedState.Row("preview.mithril",16,t-500,t),new ItemChangeFeedState.Row("preview.jewel",-1,t-500,t),new ItemChangeFeedState.Row("preview.coal",64,t-500,t)),t,true);
    }
    private static Component name(String id) {
        return NAMES.computeIfAbsent(id,key->{
            var stack=SkyBlockItemsRepo.INSTANCE.getItemStackOrDefault(key);
            return stack.isEmpty()?Component.literal(key.replace('_',' ')):stack.getHoverName().copy();
        });
    }
    private static void draw(GuiGraphicsExtractor g,HudLayout.Bounds b,List<ItemChangeFeedState.Row> rows,long now,boolean preview) {
        var font=Minecraft.getInstance().font;
        var pose=g.pose();pose.pushMatrix();pose.translate(b.x(),b.y());float scale=b.width()/(float)WIDTH;pose.scale(scale,scale);
        int y=0;
        for(var row:rows) {
            float opacity=preview?1:ItemChangeFeedState.opacity(row,now,seconds()*1000L);
            if(opacity>.03f) {
                String count=(row.amount()>0?"+":"-")+NumberFormat.getIntegerInstance(Locale.US).format(Math.abs(row.amount()))+" ";
                Component itemName=name(row.id());
                int available=Math.max(0,WIDTH-font.width(count)-4);
                if(font.width(itemName)>available) {
                    // Substring by the renderer preserves rarity colors across clipped names.
                    var shortened=Component.empty();
                    font.getSplitter().headByWidth(itemName,Math.max(0,available-font.width("…")),net.minecraft.network.chat.Style.EMPTY)
                        .visit((style,text)->{shortened.append(Component.literal(text).setStyle(style));return Optional.empty();},net.minecraft.network.chat.Style.EMPTY);
                    itemName=shortened.append("…");
                }
                int x=WIDTH-font.width(count)-font.width(itemName)-Math.round((1-opacity)*5);
                int alpha=Math.max(8,Math.round(opacity*255))<<24;
                g.text(font,count,x,y,alpha|(row.amount()>0?0x55ff55:0xff5555),true);
                g.text(font,itemName,x+font.width(count),y,alpha|0xffffff,true);
            }
            y+=LINE;
        }
        pose.popMatrix();
    }
    private ItemCollectionLog() {}
}
