package dev.uns.client;

import java.text.NumberFormat;
import java.util.*;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import tech.thatgravyboat.skyblockapi.api.profile.items.sacks.SacksAPI;
import tech.thatgravyboat.skyblockapi.api.remote.hypixel.itemdata.ItemData;
import tech.thatgravyboat.skyblockapi.api.repo.apis.SkyBlockItemsRepo;

/** Session item-gain tracker. Counts are sampled across inventory and sacks together,
 *  so moving items between those locations does not count as a new gain. */
final class ProfitTracker {
    private static final int WIDTH=292,BASE_HEIGHT=88,ROW_HEIGHT=14,MAX_ROWS=8;
    private record Tracked(String id,String name,Component styledName) {}
    private record Gain(String id,String name,Component styledName,double count) {}
    private static final Map<String,Long> previous=new HashMap<>();
    private static final Map<String,Double> previousEffective=new HashMap<>();
    private static final Map<String,Double> session=new LinkedHashMap<>();
    private static final Map<String,Double> conversionCache=new HashMap<>();
    private static List<Tracked> configured=List.of();
    private static Object world;
    private static long startedAt,lastValueUpdate,baselineUntil;
    private static int textureColor=-1,textureHeight=-1;
    private static final DashboardTexture PANEL=new DashboardTexture("custom_profit_tracker");
    private static final SmoothCanvas CANVAS=new SmoothCanvas();

    static HudLayout.Bounds bounds(int width,int height) {
        return HudLayout.bounds(13,width,height,WIDTH,BASE_HEIGHT+MAX_ROWS*ROW_HEIGHT);
    }

    static void tick(Minecraft client) {
        if(!UnsClient.STATS.flag("profitTracker",false) || client.player==null || client.level==null
                || !SkyblockContext.onSkyblock(client)) {
            world=null;
            previous.clear();
            return;
        }
        refreshConfigured();
        if(configured.isEmpty()) return;
        Map<String,Long> current=readCounts(client);
        if(world!=client.level || startedAt==0) {
            world=client.level;
            Map<String,Double> baseline=effectiveCounts(current);
            previous.clear();previous.putAll(current);previousEffective.clear();previousEffective.putAll(baseline);
            session.clear();startedAt=System.currentTimeMillis();baselineUntil=startedAt+3000;
            return;
        }
        Map<String,Double> effective=effectiveCounts(current);
        if(System.currentTimeMillis()<baselineUntil) {
            previous.clear();previous.putAll(current);
            previousEffective.clear();previousEffective.putAll(effective);
            return;
        }
        for(Tracked item:configured) {
            double now=effective.getOrDefault(item.id(),0d),before=previousEffective.getOrDefault(item.id(),0d);
            if(now>before) session.merge(item.id(),now-before,Double::sum);
        }
        previous.clear();previous.putAll(current);
        previousEffective.clear();previousEffective.putAll(effective);
        long now=System.currentTimeMillis();
        if(now-lastValueUpdate>1000) lastValueUpdate=now;
    }

    static void render(GuiGraphicsExtractor g,DeltaTracker delta) {
        Minecraft client=Minecraft.getInstance();
        if(!UnsClient.STATS.flag("profitTracker",false) || client.player==null || client.gui.screen()!=null
                || !SkyblockContext.onSkyblock(client)) return;
        refreshConfigured();
        HudLayout.Bounds b=bounds(g.guiWidth(),g.guiHeight());
        List<Gain> gains=gains();
        draw(g,b,gains,false);
    }

    static void renderPreview(GuiGraphicsExtractor g,HudLayout.Bounds b) {
        draw(g,b,List.of(new Gain("ENCHANTED_MITHRIL","Enchanted Mithril",Component.literal("Enchanted Mithril"),104),
            new Gain("GEMSTONE_FINE_JADE","Fine Jade",Component.literal("Fine Jade"),23),
            new Gain("SLUDGE_JUICE","Sludge Juice",Component.literal("Sludge Juice"),8)),true);
    }

    static void reset() {
        previous.clear();previousEffective.clear();session.clear();conversionCache.clear();startedAt=0;baselineUntil=0;world=null;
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
        long elapsed=preview?3_721_000:startedAt==0?0:System.currentTimeMillis()-startedAt;
        double total=preview?184_600:totalValue();
        drawMetric(g,font,"Profit per hour: ",money(hourly(total,elapsed)),10,27,Ui.OK,WIDTH-20);
        drawMetric(g,font,"Session total: ",money(total),10,41,Ui.ACCENT,WIDTH-20);
        drawMetric(g,font,"Time Elapsed: ",duration(elapsed),10,55,Ui.MUTED,WIDTH-20);
        int y=BASE_HEIGHT-12;
        for(int i=0;i<rows;i++) {
            Gain gain=gains.get(i);
            drawGain(g,font,gain,10,y,WIDTH-20);
            y+=ROW_HEIGHT;
        }
        if(gains.isEmpty() && !preview) vanillaText(g,font,"Add item IDs or names in module settings.",10,BASE_HEIGHT-9,Ui.MUTED,WIDTH-20);
        pose.popMatrix();
    }

    private static void drawMetric(GuiGraphicsExtractor g,net.minecraft.client.gui.Font font,
                                   String label,String value,int x,int y,int labelColor,int maxWidth) {
        g.text(font,label,x,y,HudStyle.textColor(labelColor),false);
        vanillaText(g,font,value,x+font.width(label),y,HudStyle.GOLD,Math.max(0,maxWidth-font.width(label)));
    }

    private static void drawGain(GuiGraphicsExtractor g,net.minecraft.client.gui.Font font,Gain gain,int x,int y,int maxWidth) {
        long amount=(long)Math.floor(gain.count()+1e-9);
        String count=formatCount(amount)+"x ";
        String value=money(itemValue(gain.id(),amount));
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

    private static Map<String,Long> readCounts(Minecraft client) {
        Map<String,Long> counts=new HashMap<>();
        SacksAPI.INSTANCE.getSackItems().forEach((id,count)->counts.merge(normalize(id),Math.max(0,count.longValue()),Long::sum));
        for(int i=0;i<client.player.getInventory().getContainerSize();i++) {
            ItemStack stack=client.player.getInventory().getItem(i);
            if(stack.isEmpty()) continue;
            String id=SackValues.id(stack);
            if(!id.isBlank()) counts.merge(normalize(id),(long)stack.getCount(),Long::sum);
        }
        return counts;
    }

    private static Map<String,Double> effectiveCounts(Map<String,Long> current) {
        Map<String,Double> result=new HashMap<>();
        for(Tracked target:configured) {
            double total=0;
            for(var entry:current.entrySet()) {
                double weight=conversionWeight(target.id(),entry.getKey());
                if(weight>0) total+=entry.getValue()*weight;
            }
            result.put(target.id(),total);
        }
        return result;
    }

    /** Converts recipe ingredients and compacted outputs to equivalent units of the selected item. */
    private static double conversionWeight(String target,String source) {
        if(target.equals(source)) return 1;
        String key=target+"|"+source;
        Double cached=conversionCache.get(key);
        if(cached!=null) return cached;
        double weight=downRecipeWeight(target,source,new HashSet<>(),0);
        if(weight<=0) weight=upRecipeWeight(source,target,new HashSet<>(),0);
        if(weight>0) conversionCache.put(key,weight);
        return weight;
    }

    /** Number of target units represented by one source ingredient. */
    private static double downRecipeWeight(String output,String source,Set<String> visiting,int depth) {
        if(output.equals(source)) return 1;
        if(depth>=6 || !visiting.add(output)) return 0;
        try {
            for(RecipeBrowserData.Recipe recipe:RecipeBrowserData.recipes(output))
                for(RecipeBrowserData.Ingredient ingredient:recipe.ingredients()) {
                    String id=normalize(ingredient.id());
                    if(id.isBlank()) continue;
                    if(id.equals(source)) return 1d/Math.max(1,ingredient.count());
                    double nested=downRecipeWeight(id,source,visiting,depth+1);
                    if(nested>0) return nested/Math.max(1,ingredient.count());
                }
        } finally {visiting.remove(output);}
        return 0;
    }

    /** Number of target ingredients consumed by one compacted source output. */
    private static double upRecipeWeight(String output,String target,Set<String> visiting,int depth) {
        if(output.equals(target)) return 1;
        if(depth>=6 || !visiting.add(output)) return 0;
        try {
            for(RecipeBrowserData.Recipe recipe:RecipeBrowserData.recipes(output))
                for(RecipeBrowserData.Ingredient ingredient:recipe.ingredients()) {
                    String id=normalize(ingredient.id());
                    if(id.isBlank()) continue;
                    if(id.equals(target)) return Math.max(1,ingredient.count());
                    double nested=upRecipeWeight(id,target,visiting,depth+1);
                    if(nested>0) return nested*Math.max(1,ingredient.count());
                }
        } finally {visiting.remove(output);}
        return 0;
    }

    private static void refreshConfigured() {
        String raw=UnsClient.STATS.textOption("profitTrackerItems","");
        List<Tracked> next=new ArrayList<>();
        Set<String> seen=new HashSet<>();
        for(String token:raw.split(",")) {
            String value=token.strip();if(value.isEmpty()) continue;
            String id=value.matches("[A-Za-z0-9_:.-]+")&&value.equals(value.toUpperCase(Locale.ROOT))
                ?value:SkyBlockItemsRepo.INSTANCE.getIdByName(value);
            if(id==null || id.isBlank()) id=value.toUpperCase(Locale.ROOT).replace(' ','_');
            id=normalize(id);
            if(!seen.add(id)) continue;
            String name=value;
            Component styledName=Component.literal(value);
            ItemStack stack=SkyBlockItemsRepo.INSTANCE.getItemStackOrDefault(id);
            if(!stack.isEmpty()) {styledName=stack.getHoverName();name=SackValues.clean(styledName.getString());}
            next.add(new Tracked(id,name,styledName));
        }
        if(next.equals(configured)) return;
        configured=List.copyOf(next);
        previous.clear();previousEffective.clear();session.clear();conversionCache.clear();startedAt=0;baselineUntil=0;world=null;
    }

    private static List<Gain> gains() {
        List<Gain> result=new ArrayList<>();
        for(Tracked item:configured) {
            double amount=session.getOrDefault(item.id(),0d);
            if(amount>=1) result.add(new Gain(item.id(),item.name(),item.styledName(),amount));
        }
        result.sort(Comparator.comparingDouble((Gain gain)->itemValue(gain.id(),gain.count())).reversed());
        return result;
    }

    private static double totalValue() {
        double total=0;
        for(Tracked item:configured) total+=itemValue(item.id(),session.getOrDefault(item.id(),0d));
        return total;
    }

    private static double itemValue(String id,double count) {
        Float unit=ItemData.INSTANCE.getNpcSellPrice(id);
        return unit==null?0:Math.max(0,unit.doubleValue())*Math.max(0,count);
    }

    private static double hourly(double total,long elapsed) {
        if(elapsed<=0) return 0;
        return total*3_600_000d/elapsed;
    }

    private static String money(double amount) {
        if(!Double.isFinite(amount)||amount<0) amount=0;
        if(amount>=1_000_000) return String.format(Locale.US,"%.1fm",amount/1_000_000d);
        if(amount>=1_000) return String.format(Locale.US,"%.1fk",amount/1_000d);
        return NumberFormat.getIntegerInstance(Locale.US).format(Math.round(amount));
    }

    private static String duration(long elapsed) {
        long seconds=Math.max(0,elapsed/1000),hours=seconds/3600,minutes=(seconds%3600)/60;
        return hours>0?String.format(Locale.US,"%d:%02d:%02d",hours,minutes,seconds%60):String.format(Locale.US,"%d:%02d",minutes,seconds%60);
    }

    private static String formatCount(double amount) {
        return NumberFormat.getIntegerInstance(Locale.US).format(Math.max(0,Math.round(amount)));
    }

    private static String normalize(String id) {return id==null?"":id.trim().replace('-',':').toUpperCase(Locale.ROOT);}
    private ProfitTracker() {}
}
