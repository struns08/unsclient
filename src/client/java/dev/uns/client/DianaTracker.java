package dev.uns.client;

import java.util.*;
import com.google.gson.Gson;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.entity.EquipmentSlot;
import static net.minecraft.ChatFormatting.*;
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
    // Keep the saved tracker slots stable. Slot 21 was the old warp panel.
    static final int PROFIT_SLOT=22,MOB_SLOT=23;
    private static final int WIDTH=218;
    private static final Gson JSON=new Gson();
    private static class Data {
        Map<String,Long> drops=new HashMap<>(),mobs=new HashMap<>(),since=new HashMap<>();
        long burrows,coinDigs,profitTime,mobTime;
        void merge(Data pending) {
            burrows+=pending.burrows;coinDigs+=pending.coinDigs;
            profitTime+=pending.profitTime;mobTime+=pending.mobTime;
            pending.drops.forEach((id,n)->drops.merge(id,n,Long::sum));
            pending.mobs.forEach((name,n)->mobs.merge(name,n,Long::sum));
            pending.since.forEach((name,n)->{
                if(pending.mobs.containsKey(name)) since.put(name,n);
                else since.merge(name,n,Long::sum);
            });
        }
    }
    private static Data session=new Data(),total=new Data();
    private static UUID profile;
    private static ProfitLedger ledger;
    private static Map<String,Long> previous=Map.of();
    private static final Map<String,Long> counted=new HashMap<>(),recent=new HashMap<>();
    private static boolean inventoryOpen;
    private static long baseline,lastTick,lastAction,nextUpdate;
    private static Vec3 lastPosition;
    private record Line(Component text,Component amount,Component price,String id) {
        Line(Component text) {this(text,null,null,"");}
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
            else {data.burrows=data.coinDigs=data.profitTime=0;data.drops.clear();}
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
        // Chat and inventory updates can precede the first profile packet.
        boolean first=profile==null;
        if(!first) {leave();session=new Data();}
        profile=id;
        try {total=JSON.fromJson(UnsClient.STATS.textOption("dianaStats."+id,"{}"),Data.class);}
        catch(RuntimeException badData) {total=new Data();}
        if(total==null || total.mobs==null || total.drops==null || total.since==null) total=new Data();
        if(first) {total.merge(session);save();}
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
        if(!Diana.flag(PROFIT,false) || amount<=0) return;
        var player=Minecraft.getInstance().player;
        if(player!=null) {
            var helmet=player.getItemBySlot(EquipmentSlot.HEAD);
            if("CROWN_OF_AVARICE".equals(Diana.itemId(helmet)) && attributes(helmet).getLongOr("collected_coins",0)<1_000_000_000L) return;
        }
        session.coinDigs++;total.coinDigs++;
        gain("SKYBLOCK_COIN",amount);
    }
    private static void gain(String id,long count) {
        for(var d:List.of(total,session)) d.drops.merge(id,count,Long::sum);
        long now=System.currentTimeMillis();
        recent.put(id,now);lastAction=now;save();
        if(id.equals("SKYBLOCK_COIN")) return;
        double value=count*price(id);
        String info=count+"× "+itemName(id).getString()+" · "+money(value);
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
        id=DianaRules.drop(id);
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
    private static net.minecraft.nbt.CompoundTag attributes(ItemStack stack) {
        var custom=stack.get(DataComponents.CUSTOM_DATA);
        if(custom==null) return new net.minecraft.nbt.CompoundTag();
        var tag=custom.copyTag();
        return tag.contains("ExtraAttributes")?tag.getCompoundOrEmpty("ExtraAttributes"):tag;
    }
    private static String dropId(ItemStack stack) {
        String id=Diana.itemId(stack);
        if(stack.is(net.minecraft.world.item.Items.ENCHANTED_BOOK) || id.equals("ENCHANTED_BOOK")) {
            var enchants=attributes(stack).getCompoundOrEmpty("enchantments");
            if(enchants.getIntOr("ultimate_chimera",0)==1) return "ULTIMATE_CHIMERA;1";
            if(enchants.getIntOr("looting",0)==7 || enchants.getIntOr("looting_new",0)==7) return "LOOTING_NEW;7";
        }
        if(id.equals("ATTRIBUTE_SHARD")) {
            var values=attributes(stack).getCompoundOrEmpty("attributes");
            if(values.size()==1) {
                String key=values.keySet().iterator().next();
                return "ATTRIBUTE_SHARD_"+key.toUpperCase(Locale.ROOT)+";"+values.getIntOr(key,0);
            }
            String api=tech.thatgravyboat.skyblockapi.utils.extentions.ItemStackExtensionsKt.getApiId(stack);
            if(api!=null && api.startsWith("SHARD_")) return DianaRules.drop(api);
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
        String productId=DianaRules.product(id);
        var product=BazaarAPI.INSTANCE.getProduct(productId);
        if(product==null && id.equals("LOOTING_NEW;7")) product=BazaarAPI.INSTANCE.getProduct("ENCHANTMENT_LOOTING_7");
        if(product!=null) {
            double value=source==0?product.getBuyPrice():product.getSellPrice();
            if(Double.isFinite(value) && value>0) return value;
        }
        return ProfitLedger.sellPrice(npc==null?0:npc,Pricing.INSTANCE.getPrice(productId));
    }
    private static MutableComponent text(String label,ChatFormatting color) {
        return Component.literal(label).withStyle(color);
    }
    private static Component itemName(String id) {
        return switch(id) {
            case "SKYBLOCK_COIN" -> text("Dug Out Coins",GOLD);
            case "ULTIMATE_CHIMERA;1" -> text("Chimera I",LIGHT_PURPLE).withStyle(BOLD);
            case "LOOTING_NEW;7" -> text("Looting VII",BLUE);
            case "ATTRIBUTE_SHARD_BIG_GAME_HUNTER;1" -> text("Sphinx Shard",DARK_PURPLE);
            case "ATTRIBUTE_SHARD_KING_OF_GREED;1" -> text("King Minos Shard",DARK_PURPLE);
            case "ATTRIBUTE_SHARD_MYTHOLOGICAL_FORTUNE;1" -> text("Minotaur Shard",BLUE);
            case "ATTRIBUTE_SHARD_MYTHOLOGICAL_RESISTANCE;1" -> text("Cretan Bull Shard",WHITE);
            case "ATTRIBUTE_SHARD_TREE_LURKER;1" -> text("Harpy Shard",WHITE);
            default -> {
                var item=SkyBlockItemsRepo.INSTANCE.getItemStack(id);
                if(item==null || item.isEmpty()) yield text(id.replace('_',' '),WHITE);
                var name=item.getHoverName();
                String raw=name.getString();
                if(raw.startsWith("§") && raw.length()>1) {
                    var color=ChatFormatting.getByCode(raw.charAt(1));
                    if(color!=null) yield text(SackValues.clean(raw),color);
                }
                yield name;
            }
        };
    }
    private static String money(double coins) {
        if(coins>=1e6) return String.format(Locale.ROOT,"%.2fm",coins/1e6);
        if(coins>=1e3) return String.format(Locale.ROOT,"%.1fk",coins/1e3);
        return Long.toString(Math.round(coins));
    }
    private static String search(String kind) {
        return flag(kind,"search",false)?UnsClient.STATS.textOption("diana."+kind+".query","").strip().toLowerCase(Locale.ROOT):"";
    }
    private static String number(long n) {return String.format(Locale.ROOT,"%,d",n);}
    private static Line count(String name,long n) {
        return new Line(text(name+": ",GRAY).append(text(number(n),YELLOW)));
    }
    private static void uptime(String kind,List<Line> rows,long millis) {
        if(flag(kind,"uptime",true) && (data(kind)==session || !flag(kind,"onlySession",true))) {
            String time=String.format(Locale.ROOT,"%d:%02d:%02d",millis/3600000,millis/60000%60,millis/1000%60);
            rows.add(new Line(text("Uptime: ",GRAY).append(text(time,AQUA))));
        }
    }
    private static Line creature(String mob,long n,String pct) {
        return new Line(text(" - ",GRAY).append(text(number(n)+" ",YELLOW))
            .append(text(mob,DianaRules.RARE.contains(mob)?RED:DARK_GREEN)).append(text(pct,GRAY)));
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
            rows.add(creature(mob,n,pct));
        }
        rows.add(count("Total Mythological Creatures",count));
        boolean since=false;
        for(String r:DianaRules.RARE.stream().filter(d.since::containsKey).sorted(Comparator.comparingLong(d.since::get)).toList()) {
            if(!d.mobs.containsKey(r) || !r.toLowerCase(Locale.ROOT).contains(query)) continue;
            if(!since) {rows.add(new Line(text("Creatures since:",GRAY)));since=true;}
            rows.add(new Line(text(" - ",GRAY).append(text(r,RED)).append(text(": ",GRAY)).append(text(number(d.since.get(r)),YELLOW))));
        }
        uptime(MOBS,rows,d.mobTime);
        return rows;
    }
    private static Line profitLine(String label,double amount) {
        return new Line(text(label+": ",YELLOW).append(text(money(amount)+" coins",GOLD)));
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
            String id=e.getKey();
            var label=itemName(id);
            boolean show=rows.size()<max && label.getString().toLowerCase(Locale.ROOT).contains(query);
            if(show || !flag(PROFIT,"exclude",false)) sum+=e.getValue();
            if(!show) continue;
            boolean fresh=flag(PROFIT,"recent",true) && now-recent.getOrDefault(id,0L)<10000;
            long n=id.equals("SKYBLOCK_COIN")?d.coinDigs:d.drops.get(id);
            var amount=text(n>0?number(n)+"x":"",fresh?GREEN:GRAY);
            if(fresh) amount.withStyle(BOLD);
            rows.add(new Line(label,amount,text(money(e.getValue()),GOLD),id));
        }
        rows.add(count("Burrows dug",d.burrows));
        rows.add(profitLine(d==session?"Session Profit":"Total Profit",sum));
        if(d.burrows>0) rows.add(profitLine("Profit Per Burrow",sum/d.burrows));
        if(flag(PROFIT,"hourly",true)) rows.add(profitLine("Profit Per Hour",ProfitLedger.hourly(sum,d.profitTime)));
        uptime(PROFIT,rows,d.profitTime);
        return rows;
    }
    static boolean enabled(int slot) {
        return Diana.enabled() && switch(slot) {
            case PROFIT_SLOT -> Diana.flag(PROFIT,false);
            case MOB_SLOT -> Diana.flag(MOBS,false);
            default -> false;
        };
    }
    private static List<Line> lines(int slot,boolean preview) {
        var rows=slot==MOB_SLOT?mobLines:profitLines;
        if(!preview || !rows.isEmpty()) return rows;
        return slot==MOB_SLOT?List.of(creature("Minotaur",5,""),count("Total Mythological Creatures",5)):
            List.of(new Line(text("Griffin Feather",BLUE),text("2x",GREEN),text("120k",GOLD),"GRIFFIN_FEATHER"),
                count("Burrows dug",8),profitLine("Session Profit",120000));
    }
    static HudLayout.Bounds bounds(int slot,int w,int h) {
        return HudLayout.bounds(slot,w,h,WIDTH,20+12*lines(slot,true).size());
    }
    static void drawHud(GuiGraphicsExtractor g) {
        boolean inventory=Minecraft.getInstance().gui.screen() instanceof AbstractContainerScreen<?>;
        for(int slot=PROFIT_SLOT;slot<=MOB_SLOT;slot++) {
            if(!enabled(slot) || lines(slot,false).isEmpty()) continue;
            if(slot==PROFIT_SLOT && (inventory?flag(PROFIT,"hideValue",true) && SackValueHud.visible():flag(PROFIT,"inventory",false))) continue;
            draw(g,bounds(slot,g.guiWidth(),g.guiHeight()),slot,false);
        }
    }
    static void draw(GuiGraphicsExtractor g,HudLayout.Bounds b,int slot,boolean preview) {
        HudStyle.use(64);
        var rows=lines(slot,preview);
        var pose=g.pose();pose.pushMatrix();pose.translate(b.x(),b.y());pose.scale(b.width()/(float)WIDTH,b.height()/(float)(20+12*rows.size()));
        HudStyle.graphicsFrame(g,0,0,WIDTH,20+12*rows.size());
        var title=slot==PROFIT_SLOT?text("Diana Profit Tracker",YELLOW).withStyle(BOLD):text("Mythological Creature Tracker:",GRAY);
        drawText(g,title,6,6,WIDTH-12);
        int y=18;
        for(var row:rows) {
            if(row.id.isEmpty()) drawText(g,row.text,6,y,WIDTH-12);
            else drawItem(g,row,y);
            y+=12;
        }
        pose.popMatrix();
    }
    private static void drawText(GuiGraphicsExtractor g,Component label,int x,int y,int space) {
        var font=Minecraft.getInstance().font;
        float scale=Math.min(1f,space/(float)Math.max(1,font.width(label)));
        var pose=g.pose();pose.pushMatrix();pose.translate(x,y+4*(1-scale));pose.scale(scale,scale);
        g.text(font,label,0,0,0xffffffff,true);
        pose.popMatrix();
    }
    private static void drawItem(GuiGraphicsExtractor g,Line row,int y) {
        int x=6;
        boolean table=flag(PROFIT,"table",true);
        var font=Minecraft.getInstance().font;
        String order=UnsClient.STATS.textOption("diana."+settings(PROFIT)+"order","amount,name,price");
        for(String part:order.toLowerCase(Locale.ROOT).split("[ ,]+")) {
            if(x>=WIDTH-6) break;
            if(part.equals("icon")) {
                var stack=SkyBlockItemsRepo.INSTANCE.getItemStack(row.id);
                if(stack!=null && !stack.isEmpty()) {
                    var pose=g.pose();pose.pushMatrix();pose.translate(x,y-1);pose.scale(.66f,.66f);
                    g.item(stack,0,0);pose.popMatrix();
                }
                x+=13;continue;
            }
            Component label=switch(part) {case "amount"->row.amount;case "price"->row.price;case "name"->row.text;default->null;};
            if(label==null) continue;
            int column=switch(part) {case "name"->108;case "amount"->41;default->44;};
            int size=table?column:Math.min(column,font.width(label)+5);
            drawText(g,label,x,y,Math.min(WIDTH-x-6,size-3));
            x+=size;
        }
    }
}
