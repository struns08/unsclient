package dev.uns.client;

import java.text.NumberFormat;
import java.util.*;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import tech.thatgravyboat.skyblockapi.api.events.hypixel.SacksChangeEvent;
import tech.thatgravyboat.skyblockapi.api.remote.hypixel.pricing.BazaarAPI;
import tech.thatgravyboat.skyblockapi.api.remote.hypixel.itemdata.ItemData;
import tech.thatgravyboat.skyblockapi.api.repo.apis.SkyBlockItemsRepo;

/** Session value of selected drops from the inventory and signed sack notifications. */
final class ProfitTracker {
    private static final int WIDTH=292,BASE_HEIGHT=88,ROW_HEIGHT=14,MAX_ROWS=8;
    private record Tracked(String id,String name,Component styledName) {}
    private record Gain(String id,String name,Component styledName,double count,double value) {}
    private static final Map<String,Long> previous=new HashMap<>();
    private static List<Tracked> configured=List.of();
    private static String selection;
    private static ProfitLedger ledger;
    private static Set<String> sackItems;
    private static Object world;
    private static long startedAt,lastValueUpdate,baselineUntil;
    private static boolean inventoryOpen;
    private static List<Gain> snapshot=List.of();
    private static int textureColor=-1,textureHeight=-1;
    private static final DashboardTexture PANEL=new DashboardTexture("custom_profit_tracker");
    private static final SmoothCanvas CANVAS=new SmoothCanvas();

    static HudLayout.Bounds bounds(int width,int height) {
        return HudLayout.bounds(13,width,height,WIDTH,BASE_HEIGHT+MAX_ROWS*ROW_HEIGHT);
    }

    private static long now() {return System.nanoTime()/1_000_000L;}

    static void tick(Minecraft client) {
        if(!UnsClient.STATS.flag("profitTracker",false)) {
            if(ledger!=null) reset();
            return;
        }
        if(client.player==null || client.level==null || !SkyblockContext.onSkyblock(client)) {
            world=null;
            return;
        }
        refreshConfigured();
        if(configured.isEmpty()) return;
        long time=now();
        var current=readInventory(client,SackValues::id);
        boolean open=client.gui.screen() instanceof AbstractContainerScreen<?>;
        if(world!=client.level) {
            // Ignore the initial slot sync on a new island. Warping keeps the current session.
            world=client.level;
            baselineUntil=time+3000;
            if(startedAt==0) startedAt=baselineUntil;
        } else if(!open && !inventoryOpen && time>=baselineUntil) {
            current.forEach((id,count)->ledger.change(id,count-previous.getOrDefault(id,0L),time));
            previous.forEach((id,count)->{if(!current.containsKey(id)) ledger.change(id,-count,time);});
        }
        previous.clear();
        previous.putAll(current);
        inventoryOpen=open;
        ledger.settle(time);
        if(time-lastValueUpdate>=500) {
            lastValueUpdate=time;
            snapshot=gains();
        }
    }

    static void sacks(SacksChangeEvent event) {
        Minecraft client=Minecraft.getInstance();
        long time=now();
        if(ledger==null || world==null || world!=client.level || time<baselineUntil
                || client.gui.screen() instanceof AbstractContainerScreen<?> || inventoryOpen) return;
        // SacksAPI also changes totals when opening a sack. Only the signed chat event represents a delta.
        for(var change:event.getChangedItems()) ledger.change(normalize(change.getItem()),change.getDiff(),time);
    }

    static void render(GuiGraphicsExtractor g,DeltaTracker delta) {
        Minecraft client=Minecraft.getInstance();
        if(!UnsClient.STATS.flag("profitTracker",false) || client.player==null || client.gui.screen()!=null
                || !SkyblockContext.onSkyblock(client)) return;
        refreshConfigured();
        HudLayout.Bounds b=bounds(g.guiWidth(),g.guiHeight());
        draw(g,b,snapshot,false);
    }

    static void renderPreview(GuiGraphicsExtractor g,HudLayout.Bounds b) {
        draw(g,b,List.of(new Gain("ENCHANTED_MITHRIL","Enchanted Mithril",Component.literal("Enchanted Mithril"),104,104000),
            new Gain("GEMSTONE_FINE_JADE","Fine Jade",Component.literal("Fine Jade"),23,73600),
            new Gain("SLUDGE_JUICE","Sludge Juice",Component.literal("Sludge Juice"),8,7000)),true);
    }

    static void reset() {
        previous.clear();
        configured=List.of();snapshot=List.of();selection=null;ledger=null;
        world=null;startedAt=baselineUntil=lastValueUpdate=0;inventoryOpen=false;
    }

    private static void draw(GuiGraphicsExtractor g,HudLayout.Bounds b,List<Gain> gains,boolean preview) {
        HudStyle.use(47);
        Ui.theme(UnsClient.STATS.option("uiTheme",Ui.DEFAULT_THEME,Ui.THEMES.length));
        int rows=Math.min(MAX_ROWS,gains.size());
        int h=BASE_HEIGHT+rows*ROW_HEIGHT;
        boolean background=UnsClient.STATS.flag("profitTrackerBackground",true);
        if(background && (textureColor!=HudStyle.token(Ui.ACCENT) || textureHeight!=h)) {
            PANEL.resize(WIDTH*2,h*2);
            CANVAS.begin(PANEL.pixels(),WIDTH*2,h*2,2);
            HudStyle.panel(CANVAS,WIDTH,h,Ui.ACCENT,"gem");
            CANVAS.end();PANEL.upload();textureColor=HudStyle.token(Ui.ACCENT);textureHeight=h;
        }
        float scale=b.width()/(float)WIDTH;
        if(background) PANEL.draw(g,b.x(),b.y(),b.width(),Math.round(h*scale));
        var pose=g.pose();pose.pushMatrix();pose.translate(b.x(),b.y());
        pose.scale(scale,scale);
        var font=Minecraft.getInstance().font;
        g.text(font,net.minecraft.network.chat.Component.literal("CUSTOM PROFIT").withStyle(style->style.withBold(true)),HudStyle.TITLE_X,8,Ui.ACCENT,false);
        long elapsed=preview?3_721_000:startedAt==0?0:Math.max(0,now()-startedAt);
        double total=gains.stream().mapToDouble(Gain::value).sum();
        drawMetric(g,font,"Profit per hour: ",money(ProfitLedger.hourly(total,elapsed)),10,27,Ui.OK,WIDTH-20);
        drawMetric(g,font,"Session total: ",money(total),10,41,Ui.ACCENT,WIDTH-20);
        drawMetric(g,font,"Time Elapsed: ",duration(elapsed),10,55,Ui.MUTED,WIDTH-20);
        int y=BASE_HEIGHT-12;
        for(int i=0;i<rows;i++) {
            Gain gain=gains.get(i);
            drawGain(g,font,gain,10,y,WIDTH-20);
            y+=ROW_HEIGHT;
        }
        if(gains.isEmpty() && !preview) vanillaText(g,font,configured.isEmpty()?"Select items in module settings.":"Waiting for drops…",10,BASE_HEIGHT-13,Ui.MUTED,WIDTH-20);
        pose.popMatrix();
    }

    private static void drawMetric(GuiGraphicsExtractor g,net.minecraft.client.gui.Font font,
                                   String label,String value,int x,int y,int labelColor,int maxWidth) {
        g.text(font,label,x,y,HudStyle.textColor(labelColor),false);
        vanillaText(g,font,value,x+font.width(label),y,HudStyle.GOLD,Math.max(0,maxWidth-font.width(label)));
    }

    private static void drawGain(GuiGraphicsExtractor g,net.minecraft.client.gui.Font font,Gain gain,int x,int y,int maxWidth) {
        String count=formatCount(gain.count())+"x ";
        String value=money(gain.value());
        String suffix=" - "+value;
        int nameWidth=Math.max(0,maxWidth-font.width(count)-font.width(suffix));
        Component name=gain.styledName();
        if(font.width(name)>nameWidth) {
            int available=Math.max(0,nameWidth-font.width("…"));
            String shortened=available==0?"":font.getSplitter().plainHeadByWidth(gain.name(),available,name.getStyle());
            name=Component.literal(shortened+(available==0?"":"…")).setStyle(name.getStyle());
        }
        g.text(font,count,x,y,HudStyle.textColor(Ui.TEXT),false);
        int nameX=x+font.width(count);
        g.text(font,name,nameX,y,HudStyle.textColor(Ui.TEXT),false);
        g.text(font,suffix,nameX+font.width(name),y,HudStyle.GOLD,false);
    }

    private static void vanillaText(GuiGraphicsExtractor g,net.minecraft.client.gui.Font font,
                                    String text,int x,int y,int color,int maxWidth) {
        String fitted=text;
        if(font.width(fitted)>maxWidth) {
            int available=maxWidth-font.width("…");
            fitted=available<=0?"":font.getSplitter().plainHeadByWidth(fitted,available,net.minecraft.network.chat.Style.EMPTY)+"…";
        }
        g.text(font,fitted,x,y,HudStyle.textColor(color),false);
    }

    static Map<String,Long> readInventory(Minecraft client,java.util.function.Function<ItemStack,String> itemId) {
        Map<String,Long> counts=new HashMap<>();
        var stacks=client.player.getInventory().getNonEquipmentItems();
        for(int i=0;i<stacks.size();i++) {
            if(i==8) continue; // SkyBlock menu or quiver slot.
            ItemStack stack=stacks.get(i);
            if(stack.isEmpty()) continue;
            String id=normalize(itemId.apply(stack));
            if(!id.isBlank()) counts.merge(id,(long)stack.getCount(),Long::sum);
        }
        return counts;
    }

    private static ProfitLedger.Packing packing(String id) {
        return sackItems.contains(id)?recipePacking(id):null;
    }
    static ProfitLedger.Packing recipePacking(String id) {
        for(var recipe:RecipeBrowserData.recipes(id)) {
            if(!recipe.type().equals("Crafting")) continue;
            String material=null;
            long count=0;
            for(var ingredient:recipe.ingredients()) {
                String input=normalize(ingredient.id());
                if(input.isEmpty()) {
                    if(ingredient.type().isBlank() || ingredient.type().equalsIgnoreCase("empty")) continue;
                    return null;
                }
                if(material!=null && !material.equals(input)) return null;
                material=input;
                count+=ingredient.count();
            }
            if(material!=null && count>recipe.outputCount())
                return new ProfitLedger.Packing(material,count,recipe.outputCount());
        }
        return null;
    }

    private static void refreshConfigured() {
        String raw=UnsClient.STATS.textOption("profitTrackerItems","ENCHANTED_MITHRIL");
        if(raw.equals(selection)) return;
        reset();
        selection=raw;
        List<Tracked> next=new ArrayList<>();
        Set<String> seen=new LinkedHashSet<>();
        for(String token:raw.split(",")) {
            String value=token.strip();if(value.isEmpty()) continue;
            String id=value.matches("[A-Za-z0-9_:.-]+")&&value.equals(value.toUpperCase(Locale.ROOT))
                ?value:SkyBlockItemsRepo.INSTANCE.getIdByName(value);
            if(id==null || id.isBlank()) id=value.toUpperCase(Locale.ROOT).replace(' ','_');
            id=normalize(id);
            if(!seen.add(id)) continue;
            String name=value;
            Component styledName=Component.literal(value);
            ItemStack stack=SkyBlockItemsRepo.INSTANCE.getItemStack(id);
            if(stack!=null && !stack.isEmpty()) {styledName=stack.getHoverName();name=SackValues.clean(styledName.getString());}
            next.add(new Tracked(id,name,styledName));
        }
        configured=List.copyOf(next);
        sackItems=new HashSet<>(seen);
        for(String id:SackValues.grindableItemIds()) sackItems.add(normalize(id));
        ledger=new ProfitLedger(seen,ProfitTracker::packing);
    }

    private static List<Gain> gains() {
        List<Gain> result=new ArrayList<>();
        boolean bazaar=UnsClient.STATS.flag("profitTrackerBazaar",true);
        for(Tracked item:configured) {
            double amount=ledger.count(item.id());
            if(amount<=0) continue;
            Float npc=ItemData.INSTANCE.getNpcSellPrice(item.id());
            var product=bazaar?BazaarAPI.INSTANCE.getProduct(item.id()):null;
            double unit=ProfitLedger.sellPrice(npc==null?0:npc.doubleValue(),product==null?0:product.getSellPrice());
            result.add(new Gain(item.id(),item.name(),item.styledName(),amount,unit*amount));
        }
        result.sort(Comparator.comparingDouble(Gain::value).reversed());
        return List.copyOf(result);
    }

    private static String money(double amount) {
        if(!Double.isFinite(amount)||amount<0) amount=0;
        if(amount>=1_000_000) return String.format(Locale.US,"%.1fm",amount/1_000_000d);
        if(amount>=1_000) return String.format(Locale.US,"%.1fk",amount/1_000d);
        var number=NumberFormat.getNumberInstance(Locale.US);
        number.setMaximumFractionDigits(2);
        return number.format(amount);
    }

    private static String duration(long elapsed) {
        long seconds=Math.max(0,elapsed/1000),hours=seconds/3600,minutes=(seconds%3600)/60;
        return hours>0?String.format(Locale.US,"%d:%02d:%02d",hours,minutes,seconds%60):String.format(Locale.US,"%d:%02d",minutes,seconds%60);
    }

    private static String formatCount(double amount) {
        if(amount>0 && amount<.000001) return "<0.000001";
        var number=NumberFormat.getNumberInstance(Locale.US);
        number.setMaximumFractionDigits(6);
        return number.format(amount);
    }

    private static String normalize(String id) {return id==null?"":id.trim().replace('-',':').toUpperCase(Locale.ROOT);}
    private ProfitTracker() {}
}
