package dev.uns.client;

import java.util.*;
import com.google.gson.Gson;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.phys.Vec3;
import tech.thatgravyboat.skyblockapi.api.events.hypixel.SacksChangeEvent;
import tech.thatgravyboat.skyblockapi.api.profile.profile.ProfileAPI;
import tech.thatgravyboat.skyblockapi.api.remote.hypixel.pricing.BazaarAPI;
import tech.thatgravyboat.skyblockapi.api.remote.hypixel.pricing.Pricing;
import tech.thatgravyboat.skyblockapi.api.remote.hypixel.itemdata.ItemData;
import tech.thatgravyboat.skyblockapi.api.repo.apis.SkyBlockItemsRepo;

/** Session and profile totals for the two Diana trackers. */
final class DianaTracker {
    static final String PROFIT="profit",MOBS="mobs";
    static final int WARP_SLOT=21,PROFIT_SLOT=22,MOB_SLOT=23;
    private static final Gson JSON=new Gson();
    private static class Data {
        Map<String,Long> drops=new HashMap<>(),mobs=new HashMap<>(),since=new HashMap<>();
        long burrows,profitTime,mobTime;
    }
    private static Data session=new Data(),total=new Data();
    private static UUID profile;
    private static ProfitLedger ledger;
    private static Map<String,Long> previous=Map.of();
    private static final Map<String,Long> counted=new HashMap<>(),recent=new HashMap<>();
    private static boolean inventoryOpen;
    private static long baseline,lastTick,lastAction,nextUpdate;
    private static Vec3 lastPosition;
    private record Line(String text,String amount,String price,String id,int color) {
        Line(String text) {this(text,"","","",0xffe1e5f0);}
    }
    private static List<Line> profitLines=List.of(),mobLines=List.of();
    private DianaTracker() {}

    static String settings(String kind) {
        return Diana.flag(kind+".universal",false)?"universal.":kind+".";
    }
    private static boolean flag(String kind,String key,boolean fallback) {return Diana.flag(settings(kind)+key,fallback);}
    private static int option(String kind,String key,int fallback,int size) {return Diana.option(settings(kind)+key,fallback,size);}
    private static Data data(String kind) {
        return switch(option(kind,"mode",2,3)) {
            case 0 -> total;
            case 1 -> session;
            default -> Diana.flag(kind+".session",true)?session:total;
        };
    }
    private static void save() {
        if(profile!=null) UnsClient.STATS.setTextOption("dianaStats."+profile,JSON.toJson(total));
        nextUpdate=0;
    }
    static void clear(String kind) {
        for(var data:List.of(session,total)) {
            if(kind.equals(MOBS)) {data.mobs.clear();data.since.clear();data.mobTime=0;}
            else {data.burrows=data.profitTime=0;data.drops.clear();}
        }
        if(kind.equals(PROFIT)) resetLedger();
        save();
    }
    private static void resetLedger() {
        ledger=null;previous=Map.of();counted.clear();recent.clear();
    }
    static void leave() {
        if(lastTick==0) return;
        settle(Long.MAX_VALUE);
        resetLedger();save();
        lastTick=0;lastPosition=null;profitLines=mobLines=List.of();
    }
    static void disconnect() {
        leave();profile=null;session=new Data();total=new Data();
    }
    private static void loadProfile(UUID id) {
        leave();profile=id;session=new Data();
        try {total=JSON.fromJson(UnsClient.STATS.textOption("dianaStats."+id,"{}"),Data.class);}
        catch(RuntimeException badData) {total=new Data();}
        if(total==null || total.mobs==null || total.drops==null || total.since==null) total=new Data();
    }
    static void burrow() {
        lastAction=System.currentTimeMillis();
        if(!Diana.flag(PROFIT,false)) return;
        total.burrows++;session.burrows++;save();
    }
    static void mob(String name) {
        lastAction=System.currentTimeMillis();
        for(var d:List.of(total,session)) {
            d.mobs.merge(name,1L,Long::sum);
            for(String r:DianaRules.RARE) d.since.put(r,r.equals(name)?0:d.since.getOrDefault(r,0L)+1);
        }
        save();
    }
    static void coins(long amount) {
        if(Diana.flag(PROFIT,false) && amount>0) gain("SKYBLOCK_COIN",amount);
    }
    private static void gain(String id,long count) {
        for(var d:List.of(total,session)) d.drops.merge(id,count,Long::sum);
        long now=System.currentTimeMillis();
        recent.put(id,now);lastAction=now;save();
        if(id.equals("SKYBLOCK_COIN")) return;
        double value=count*price(id);
        String info=count+"× "+name(id)+" · "+money(value);
        var mc=Minecraft.getInstance();
        if(flag(PROFIT,"chat",true) && value>option(PROFIT,"minChat",4999999,20000000) && mc.player!=null)
            mc.player.sendSystemMessage(Component.literal(info).withColor(0xffca6a));
        if(flag(PROFIT,"title",true) && value>option(PROFIT,"minTitle",4999999,50000000)) Diana.title(info);
    }
    static void sacks(SacksChangeEvent event) {
        if(ledger==null || !Diana.flag(PROFIT,false) || System.currentTimeMillis()<baseline || inventoryOpen
                || Minecraft.getInstance().gui.screen() instanceof AbstractContainerScreen<?>) return;
        for(var change:event.getChangedItems()) change(change.getItem(),change.getDiff(),System.currentTimeMillis());
    }
    private static void change(String id,long delta,long now) {
        if(delta==0 || id==null) return;
        id=id.replace(':',';').replace('-',';');
        if(DianaRules.DROPS.contains(id) && !id.equals("SKYBLOCK_COIN")) ledger.change(id,delta,now);
    }
    private static void settle(long now) {
        if(ledger==null) return;
        ledger.settle(now);
        for(String id:DianaRules.DROPS) {
            long count=(long)ledger.count(id),delta=count-counted.getOrDefault(id,0L);
            if(delta>0) {counted.put(id,count);gain(id,delta);}
        }
    }
    private static String dropId(ItemStack stack) {
        String id=Diana.itemId(stack);
        if(stack.is(net.minecraft.world.item.Items.ENCHANTED_BOOK) || id.equals("ENCHANTED_BOOK")) {
            var custom=stack.get(DataComponents.CUSTOM_DATA);
            if(custom!=null) {
                var enchants=custom.copyTag().getCompoundOrEmpty("enchantments");
                if(enchants.getIntOr("ultimate_chimera",0)==1) return "ULTIMATE_CHIMERA;1";
                if(enchants.getIntOr("looting",0)==7 || enchants.getIntOr("looting_new",0)==7) return "LOOTING_NEW;7";
            }
        }
        if(id.equals("ATTRIBUTE_SHARD")) {
            String api=tech.thatgravyboat.skyblockapi.utils.extentions.ItemStackExtensionsKt.getApiId(stack);
            if(api!=null && api.startsWith("SHARD_")) return "ATTRIBUTE_"+api+";1";
        }
        return id;
    }
    private static void inventory(Minecraft mc,long now) {
        if(ledger==null) {
            ledger=new ProfitLedger(DianaRules.DROPS,id->DianaRules.DROPS.contains(id)?ProfitTracker.recipePacking(id):null);
            baseline=now+2500;
        }
        var current=ProfitTracker.readInventory(mc,DianaTracker::dropId);
        boolean open=mc.gui.screen() instanceof AbstractContainerScreen<?>;
        if(!inventoryOpen && !open && now>=baseline) {
            current.forEach((id,count)->change(id,count-previous.getOrDefault(id,0L),now));
            previous.forEach((id,count)->{if(!current.containsKey(id)) change(id,-count,now);});
        }
        previous=current;inventoryOpen=open;
        settle(now);
    }
    static void tick(Minecraft mc,long now) {
        UUID id=ProfileAPI.INSTANCE.getProfileUuid();
        if(id!=null && !id.equals(profile)) loadProfile(id);
        Vec3 position=mc.player.position();
        if(lastPosition==null || !position.equals(lastPosition) || mc.options.keyUse.isDown() || mc.options.keyAttack.isDown()) lastAction=now;
        lastPosition=position;
        long elapsed=lastTick==0?0:Math.clamp(now-lastTick,0,1000);
        lastTick=now;
        if(Diana.flag(PROFIT,false)) {
            inventory(mc,now);
            if(now-lastAction<15000L*(1+option(PROFIT,"afk",3,60))) {session.profitTime+=elapsed;total.profitTime+=elapsed;}
        } else if(ledger!=null) resetLedger();
        if(Diana.flag(MOBS,false) && now-lastAction<15000L*(1+option(MOBS,"afk",3,60))) {
            session.mobTime+=elapsed;total.mobTime+=elapsed;
        }
        if(now>=nextUpdate) {
            if(Diana.flag(PROFIT,false)) profitLines=profits(now);
            if(Diana.flag(MOBS,false)) mobLines=creatures();
            nextUpdate=now+500;
        }
    }
    private static double price(String id) {
        if(id.equals("SKYBLOCK_COIN")) return 1;
        int source=option(PROFIT,"source",0,3);
        Float npc=ItemData.INSTANCE.getNpcSellPrice(id);
        if(source==2) return npc==null?0:npc;
        var product=BazaarAPI.INSTANCE.getProduct(id);
        if(product!=null) return source==0?product.getBuyPrice():product.getSellPrice();
        return Math.max(npc==null?0:npc,Pricing.INSTANCE.getPrice(id));
    }
    private static String name(String id) {
        if(id.equals("SKYBLOCK_COIN")) return "Dug Out Coins";
        var item=SkyBlockItemsRepo.INSTANCE.getItemStack(id);
        if(item!=null && !item.isEmpty()) return SackValues.clean(item.getHoverName().getString());
        return id.replace('_',' ');
    }
    private static String money(double coins) {
        if(coins>=1e6) return String.format(Locale.ROOT,"%.2fm",coins/1e6);
        if(coins>=1e3) return String.format(Locale.ROOT,"%.1fk",coins/1e3);
        return Long.toString(Math.round(coins));
    }
    private static String search(String kind) {
        return flag(kind,"search",false)?UnsClient.STATS.textOption("diana."+kind+".query","").strip().toLowerCase(Locale.ROOT):"";
    }
    private static void uptime(String kind,List<Line> rows,long millis) {
        if(flag(kind,"uptime",true) && (data(kind)==session || !flag(kind,"onlySession",true)))
            rows.add(new Line(String.format(Locale.ROOT,"Uptime  %d:%02d:%02d",millis/3600000,millis/60000%60,millis/1000%60)));
    }
    private static List<Line> creatures() {
        var d=data(MOBS);
        List<Line> rows=new ArrayList<>();
        long count=d.mobs.values().stream().mapToLong(Long::longValue).sum();
        String query=search(MOBS);
        for(var entry:d.mobs.entrySet().stream().sorted(Map.Entry.<String,Long>comparingByValue().reversed()).toList()) {
            String mob=entry.getKey();
            long n=entry.getValue();
            if(n==0 || !mob.toLowerCase(Locale.ROOT).contains(query)) continue;
            String pct=Diana.flag("percent",false)?String.format(Locale.ROOT,"  %.1f%%",100d*n/count):"";
            rows.add(new Line(mob+"  "+n+pct,"","","",DianaRules.RARE.contains(mob)?0xffff6565:0xff85ce80));
        }
        rows.add(new Line("Total creatures  "+count));
        for(String r:DianaRules.RARE) if(d.mobs.containsKey(r) && d.since.containsKey(r) && r.toLowerCase(Locale.ROOT).contains(query))
            rows.add(new Line("Since "+r+"  "+d.since.get(r)));
        uptime(MOBS,rows,d.mobTime);
        return rows;
    }
    private static List<Line> profits(long now) {
        var d=data(PROFIT);
        List<Line> rows=new ArrayList<>();
        String query=search(PROFIT);
        int max=option(PROFIT,"limit",7,28)+3;
        double sum=0;
        Map<String,Double> worth=new HashMap<>();
        d.drops.forEach((id,n)->worth.put(id,n*price(id)));
        for(var e:worth.entrySet().stream().sorted(Map.Entry.<String,Double>comparingByValue().reversed()).toList()) {
            String id=e.getKey(),label=name(id);
            boolean show=rows.size()<max && label.toLowerCase(Locale.ROOT).contains(query);
            if(show || !flag(PROFIT,"exclude",false)) sum+=e.getValue();
            if(!show) continue;
            int color=flag(PROFIT,"recent",true) && now-recent.getOrDefault(id,0L)<5000?0xff74c35c:0xffe1e5f0;
            rows.add(new Line(label,d.drops.get(id)+"×",money(e.getValue()),id,color));
        }
        rows.add(new Line("Burrows dug  "+d.burrows));
        rows.add(new Line("Profit  "+money(sum)+(d.burrows==0?"":"  ·  "+money(sum/d.burrows)+"/burrow")));
        if(flag(PROFIT,"hourly",true)) rows.add(new Line("Per hour  "+money(ProfitLedger.hourly(sum,d.profitTime))));
        uptime(PROFIT,rows,d.profitTime);
        return rows;
    }
    static boolean enabled(int slot) {
        return Diana.enabled() && switch(slot) {
            case WARP_SLOT -> Diana.flag("warp",false);
            case PROFIT_SLOT -> Diana.flag(PROFIT,false);
            case MOB_SLOT -> Diana.flag(MOBS,false);
            default -> false;
        };
    }
    private static List<Line> lines(int slot,boolean preview) {
        if(slot==WARP_SLOT) return List.of();
        var rows=slot==MOB_SLOT?mobLines:profitLines;
        if(!preview || !rows.isEmpty()) return rows;
        return slot==MOB_SLOT?List.of(new Line("Minotaur  5"),new Line("Total creatures  5")):
            List.of(new Line("Griffin Feather","2×","120k","GRIFFIN_FEATHER",0xff85ce80),new Line("Burrows dug  8"),new Line("Profit  120k"));
    }
    static HudLayout.Bounds bounds(int slot,int w,int h) {
        return HudLayout.bounds(slot,w,h,slot==WARP_SLOT?144:192,20+12*lines(slot,true).size());
    }
    static void drawHud(GuiGraphicsExtractor g,DianaRules.Warp warp) {
        boolean inventory=Minecraft.getInstance().gui.screen() instanceof AbstractContainerScreen<?>;
        for(int slot=WARP_SLOT;slot<=MOB_SLOT;slot++) {
            if(!enabled(slot) || slot==WARP_SLOT && (warp==null || inventory)) continue;
            if(slot==PROFIT_SLOT && (inventory?flag(PROFIT,"hideValue",true) && SackValueHud.visible():flag(PROFIT,"inventory",false))) continue;
            draw(g,bounds(slot,g.guiWidth(),g.guiHeight()),slot,false,warp);
        }
    }
    static void draw(GuiGraphicsExtractor g,HudLayout.Bounds b,int slot,boolean preview,DianaRules.Warp warp) {
        HudStyle.use(64);
        int width=slot==WARP_SLOT?144:192;
        var rows=lines(slot,preview);
        var pose=g.pose();pose.pushMatrix();pose.translate(b.x(),b.y());pose.scale(b.width()/(float)width,b.height()/(float)(20+12*rows.size()));
        HudStyle.graphicsFrame(g,0,0,width,20+12*rows.size());
        String title=switch(slot) {
            case WARP_SLOT -> "Warp · "+(warp==null?"Castle":warp.name())+(UnsClient.dianaWarpKey.isUnbound()?"":
                "  ["+UnsClient.dianaWarpKey.getTranslatedKeyMessage().getString()+"]");
            case PROFIT_SLOT -> "Diana Profit Tracker";
            default -> "Mythological Creature Tracker";
        };
        var font=Minecraft.getInstance().font;
        HudFont.draw(g,font,HudFont.fit(title,width-12),6,6,HudStyle.design()==1?0xff473812:HudStyle.GOLD,false);
        int y=18;
        for(var row:rows) {
            if(row.id.isEmpty()) HudFont.draw(g,font,HudFont.fit(row.text,width-12),6,y,row.color,false);
            else drawItem(g,row,y,width);
            y+=12;
        }
        pose.popMatrix();
    }
    private static void drawItem(GuiGraphicsExtractor g,Line row,int y,int width) {
        int x=6;
        boolean table=flag(PROFIT,"table",true);
        var font=Minecraft.getInstance().font;
        String order=UnsClient.STATS.textOption("diana."+settings(PROFIT)+"order","amount,name,price");
        for(String part:order.toLowerCase(Locale.ROOT).split("[ ,]+")) {
            if(x>=width-6) break;
            if(part.equals("icon")) {
                var stack=SkyBlockItemsRepo.INSTANCE.getItemStack(row.id);
                if(stack!=null && !stack.isEmpty()) {
                    var pose=g.pose();pose.pushMatrix();pose.translate(x,y-1);pose.scale(.66f,.66f);
                    g.item(stack,0,0);pose.popMatrix();
                }
                x+=13;continue;
            }
            String text=switch(part) {case "amount"->row.amount;case "price"->row.price;case "name"->row.text;default->"";};
            if(text.isEmpty()) continue;
            int size=table?switch(part) {case "name"->86;case "amount"->39;default->42;}:font.width(text)+5;
            var label=HudFont.fit(text,Math.min(width-x-6,size-3));
            HudFont.draw(g,font,label,x,y,row.color,false);
            x+=table?size:font.width(label)+5;
        }
    }
}
