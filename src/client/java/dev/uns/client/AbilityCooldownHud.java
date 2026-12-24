package dev.uns.client;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemCooldowns;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Displays item cooldowns received by Minecraft or inferred from SkyBlock ability lore. */
public final class AbilityCooldownHud {
    static final int WIDTH=218;
    private static final int HEADER_HEIGHT=25,ROW_HEIGHT=22;
    private static final long NANOS_PER_TICK=50_000_000L;
    private static final Map<Identifier,Integer> COOLDOWN_TICKS=new HashMap<>();
    private static final Map<String,Long> LORE_DEADLINES=new HashMap<>();
    // Keep server corrections separate so vanilla cooldown percentages cannot replace them.
    private static final Map<String,Long> CHAT_DEADLINES=new HashMap<>();
    private static final String MINING_KEY="mining-ability|pickaxe";
    // SkyBlock often puts the ability name and its RIGHT CLICK hint on separate lore lines.
    private static final Pattern ABILITY=Pattern.compile("^(?:⦾\\s*)?Ability:.*$",Pattern.CASE_INSENSITIVE);
    private static final Pattern COOLDOWN=Pattern.compile("^Cooldown:\\s*([0-9]+(?:\\.[0-9]+)?)s$",Pattern.CASE_INSENSITIVE);
    private static final Pattern COOLDOWN_MESSAGE=Pattern.compile("(?i)^(This ability|Your Pickaxe ability) is on cooldown for ([0-9]+(?:\\.[0-9]+)?)s[.!]?$");
    private static final Pattern MINING_USED=Pattern.compile("(?i)^You used your (Pickobulus|Mining Speed Boost|Maniac Miner) Pickaxe Ability!$");
    private static final Pattern MINING_ABILITY=Pattern.compile("(?i)\\b(Pickobulus|Mining Speed Boost|Maniac Miner)\\b");
    private static final DashboardTexture TEXTURE=new DashboardTexture("ability_cooldowns");
    private static final SmoothCanvas CANVAS=new SmoothCanvas();
    private static ItemCooldowns tracked;
    private static String textureKey="";
    private static String lastUsedKey="";
    private static long lastUsedAt;
    private static boolean lastUsedPickobulus;
    private static ItemStack lastUsedStack=ItemStack.EMPTY,miningStack=ItemStack.EMPTY;

    private record Entry(ItemStack stack,long remainingNanos) {}

    private AbilityCooldownHud() {}

    static void abilityReady(String name) {
        for(String key:List.of(MINING_KEY,"mining-ability|drill","mining-ability|"+name.toLowerCase(Locale.ROOT))) {
            LORE_DEADLINES.remove(key);
            CHAT_DEADLINES.put(key,0L);
        }
    }

    static int previewHeight() { return panelHeight(2); }

    static void tick(Minecraft client) {
        ItemCooldowns current=client.player==null?null:client.player.getCooldowns();
        if(current!=tracked) {
            COOLDOWN_TICKS.clear();
            LORE_DEADLINES.clear();
            CHAT_DEADLINES.clear();AbilityReady.reset();
            tracked=current;
            lastUsedKey="";
            lastUsedAt=0;
            lastUsedPickobulus=false;
            lastUsedStack=miningStack=ItemStack.EMPTY;
        }
        long now=System.nanoTime();
        LORE_DEADLINES.entrySet().removeIf(entry->entry.getValue()<=now);
    }

    static void itemUsed(ItemStack stack) {
        var client=Minecraft.getInstance();
        if(client.player==null || !SkyblockContext.onSkyblock(client)) return;
        String key=itemKey(stack);
        long now=System.nanoTime();
        lastUsedKey=key;
        lastUsedAt=now;
        lastUsedPickobulus=hasPickobulus(stack,client);
        lastUsedStack=stack.copy();
        // Attempting use (including opening a chest) does not confirm an ability cast.
    }

    private static boolean hasPickobulus(ItemStack stack,Minecraft client) {
        var lore=stack.get(DataComponents.LORE);
        if(lore!=null) for(var line:lore.lines())
            if(line.getString().replaceAll("§.","").toLowerCase(Locale.ROOT).contains("pickobulus")) return true;
        String id=tech.thatgravyboat.skyblockapi.utils.extentions.ItemStackExtensionsKt.getSkyBlockId(stack);
        if(id==null || !id.toUpperCase(Locale.ROOT).contains("DRILL")) return false;
        return SkyblockContext.tabLines(client).stream().anyMatch(line->line.strip().startsWith("Pickobulus:"));
    }
    static void chat(String raw) {
        var client=Minecraft.getInstance();
        if(client.player==null || !SkyblockContext.onSkyblock(client)) return;
        String plain=raw.replaceAll("§.","").replace('\u00a0',' ').strip();
        if(MINING_USED.matcher(plain).matches()) {
            rememberMiningTool(client);
            CHAT_DEADLINES.remove(MINING_KEY);
            long duration=cooldownDuration(miningStack);
            if(duration>0) LORE_DEADLINES.put(MINING_KEY,System.nanoTime()+duration);
            return;
        }
        Matcher matcher=COOLDOWN_MESSAGE.matcher(plain);
        if(!matcher.matches()) return;
        boolean miningMessage=matcher.group(1).equalsIgnoreCase("Your Pickaxe ability");
        if(miningMessage) rememberMiningTool(client);
        else if(lastUsedKey.isEmpty() || System.nanoTime()-lastUsedAt>2_000_000_000L) {
            var held=client.player.getMainHandItem();
            if(held.isEmpty()) return;
            lastUsedKey=itemKey(held);lastUsedPickobulus=hasPickobulus(held,client);
        }
        try {
            long remaining=(long)(Double.parseDouble(matcher.group(2))*1_000_000_000L);
            if(remaining>=0) {
                long deadline=System.nanoTime()+remaining;
                String key=miningMessage?MINING_KEY:lastUsedKey;
                CHAT_DEADLINES.put(key,deadline);
                LORE_DEADLINES.remove(key);
                if(key.startsWith("mining-ability|"))
                    AbilityReady.coolingDown(lastUsedPickobulus?"Pickobulus":"");
            }
        } catch(NumberFormatException ignored) {}
    }
    private static void rememberMiningTool(Minecraft client) {
        if(!lastUsedStack.isEmpty() && System.nanoTime()-lastUsedAt<2_000_000_000L && isMiningTool(lastUsedStack))
            miningStack=lastUsedStack.copy();
        else if(isMiningTool(client.player.getMainHandItem())) miningStack=client.player.getMainHandItem().copy();
        else if(miningStack.isEmpty()) {
            var inv=client.player.getInventory();
            for(int i=0;i<inv.getContainerSize();i++) if(isMiningTool(inv.getItem(i))) {miningStack=inv.getItem(i).copy();break;}
        }
    }
    private static boolean isMiningTool(ItemStack stack) {
        if(stack.isEmpty()) return false;
        if(stack.is(net.minecraft.tags.ItemTags.PICKAXES)) return true;
        String id=tech.thatgravyboat.skyblockapi.utils.extentions.ItemStackExtensionsKt.getSkyBlockId(stack);
        return id!=null && (id.contains("DRILL") || id.contains("PICKAXE") || id.contains("GAUNTLET"));
    }

    public static void cooldownStarted(ItemCooldowns cooldowns,Identifier group,int durationTicks) {
        Minecraft client=Minecraft.getInstance();
        if(client.player==null || client.player.getCooldowns()!=cooldowns) return;
        if(tracked!=cooldowns) {
            COOLDOWN_TICKS.clear();
            tracked=cooldowns;
        }
        if(durationTicks<=0) {
            COOLDOWN_TICKS.remove(group);
            return;
        }
        COOLDOWN_TICKS.put(group,durationTicks);
    }

    public static void cooldownEnded(ItemCooldowns cooldowns,Identifier group) {
        if(cooldowns==tracked) COOLDOWN_TICKS.remove(group);
    }

    static void render(GuiGraphicsExtractor graphics,DeltaTracker delta) {
        Minecraft client=Minecraft.getInstance();
        if(!UnsClient.STATS.flag("abilityCooldownHud",false) || client.player==null
            || client.gui.screen()!=null || !SkyblockContext.onSkyblock(client)) return;
        List<Entry> entries=activeEntries(client);
        if(entries.isEmpty()) return;
        Ui.theme(UnsClient.STATS.option("uiTheme",Ui.DEFAULT_THEME,Ui.THEMES.length));
        int height=panelHeight(entries.size());
        var bounds=HudLayout.bounds(5,graphics.guiWidth(),graphics.guiHeight(),WIDTH,height);
        draw(graphics,bounds,entries);
    }

    static void renderPreview(GuiGraphicsExtractor graphics,HudLayout.Bounds bounds) {
        Ui.theme(UnsClient.STATS.option("uiTheme",Ui.DEFAULT_THEME,Ui.THEMES.length));
        draw(graphics,bounds,previewEntries());
    }

    private static List<Entry> activeEntries(Minecraft client) {
        ItemCooldowns cooldowns=client.player.getCooldowns();
        var inventory=client.player.getInventory();
        long now=System.nanoTime();
        Map<String,Entry> entries=new LinkedHashMap<>();
        long miningDeadline=CHAT_DEADLINES.getOrDefault(MINING_KEY,LORE_DEADLINES.getOrDefault(MINING_KEY,0L));
        if(miningDeadline>now && !miningStack.isEmpty()) entries.put(MINING_KEY,new Entry(miningStack,miningDeadline-now));
        for(int i=0;i<inventory.getContainerSize();i++) {
            ItemStack stack=inventory.getItem(i);
            if(stack.isEmpty()) continue;
            Identifier group=cooldowns.getCooldownGroup(stack);
            boolean vanillaCooldown=cooldowns.isOnCooldown(stack);
            String key=itemKey(stack);
            if(CHAT_DEADLINES.containsKey(key)) {
                long remaining=CHAT_DEADLINES.get(key)-now;
                if(remaining>0) entries.putIfAbsent(key,new Entry(stack,remaining));
                continue;
            }
            if(vanillaCooldown) {
                long durationTicks=COOLDOWN_TICKS.getOrDefault(group,0);
                long durationNanos=durationTicks>0?durationTicks*NANOS_PER_TICK:cooldownDuration(stack);
                float remaining=cooldowns.getCooldownPercent(stack,0);
                long remainingNanos=(long)(durationNanos*remaining);
                if(remainingNanos>0) {
                    LORE_DEADLINES.remove(key);
                    entries.putIfAbsent(key,new Entry(stack,remainingNanos));
                    continue;
                }
            }
            long expiresAt=LORE_DEADLINES.getOrDefault(key,0L);
            if(expiresAt<=now) continue;
            entries.putIfAbsent(key,new Entry(stack,expiresAt-now));
        }
        List<Entry> result=new ArrayList<>(entries.values());
        result.sort(Comparator.comparingLong(Entry::remainingNanos));
        return result;
    }

    private static long cooldownDuration(ItemStack stack) {
        var lore=stack.get(DataComponents.LORE);
        if(lore==null) return 0;
        boolean ability=false;
        long duration=0;
        for(var component:lore.lines()) {
            String line=component.getString().replaceAll("§.","").strip();
            if(ABILITY.matcher(line).matches()) {
                ability=true;
                continue;
            }
            if(!ability) continue;
            Matcher matcher=COOLDOWN.matcher(line);
            if(matcher.matches()) try {
                duration=Math.max(duration,(long)(Double.parseDouble(matcher.group(1))*1_000_000_000L));
            } catch(NumberFormatException ignored) {}
        }
        return duration;
    }

    private static String itemKey(ItemStack stack) {
        if(isMiningTool(stack)) return MINING_KEY;
        String skyblockId=tech.thatgravyboat.skyblockapi.utils.extentions.ItemStackExtensionsKt.getSkyBlockId(stack);
        if(skyblockId!=null && skyblockId.toUpperCase(Locale.ROOT).contains("DRILL"))
            return "mining-ability|drill";
        var lore=stack.get(DataComponents.LORE);
        if(lore!=null) for(var line:lore.lines()) {
            String text=line.getString().replaceAll("§.","").strip();
            Matcher mining=MINING_ABILITY.matcher(text);
            if(mining.find()) return "mining-ability|"+mining.group(1).toLowerCase(Locale.ROOT);
        }
        String abilities=lore==null?"":lore.lines().stream().map(line->line.getString().replaceAll("§.","").strip())
            .filter(line->line.startsWith("Ability:") || line.startsWith("⦾ Ability:") || COOLDOWN.matcher(line).matches())
            .reduce((first,next)->first+"|"+next).orElse("");
        return BuiltInRegistries.ITEM.getKey(stack.getItem())+"|"+stack.getHoverName().getString()+"|"+abilities;
    }

    private static List<Entry> previewEntries() {
        return List.of(new Entry(new ItemStack(Items.DIAMOND_PICKAXE),18_400_000_000L),
            new Entry(new ItemStack(Items.ENDER_PEARL),8_700_000_000L));
    }

    private static int panelHeight(int rows) { return HEADER_HEIGHT+rows*ROW_HEIGHT+5; }

    private static void draw(GuiGraphicsExtractor graphics,HudLayout.Bounds bounds,List<Entry> entries) {
        HudStyle.use(22);
        int color=VisualFeatures.color(UnsClient.STATS.option("cooldownHudColor",7,VisualFeatures.PALETTE.length));
        int height=panelHeight(entries.size());
        prepareTexture(height,entries.size(),color);
        TEXTURE.draw(graphics,bounds.x(),bounds.y(),bounds.width(),bounds.height());
        float scale=bounds.width()/(float)WIDTH;
        var pose=graphics.pose();
        pose.pushMatrix();
        pose.translate(bounds.x(),bounds.y());
        pose.scale(scale,scale);
        var font=Minecraft.getInstance().font;
        HudFont.draw(graphics,font,HudFont.bold("ABILITY COOLDOWNS"),HudStyle.TITLE_X,9,color,false);
        for(int i=0;i<entries.size();i++) {
            Entry entry=entries.get(i);
            int rowY=HEADER_HEIGHT+i*ROW_HEIGHT;
            var time=HudFont.bold(formatTime(entry.remainingNanos));
            var name=HudFont.fit(entry.stack.getHoverName().getString(),WIDTH-50-font.width(time));
            graphics.item(entry.stack,8,rowY+2);
            HudFont.draw(graphics,font,name,31,rowY+7,HudStyle.LABEL,false);
            HudFont.draw(graphics,font,time,WIDTH-10-font.width(time),rowY+7,entry.remainingNanos<=3_000_000_000L?Ui.OK:color,false);
        }
        pose.popMatrix();
    }

    private static void prepareTexture(int height,int rows,int accent) {
        String key=height+"|"+rows+"|"+accent+"|"+HudStyle.design();
        if(key.equals(textureKey)) return;
        TEXTURE.resize(WIDTH*2,height*2);
        CANVAS.begin(TEXTURE.pixels(),WIDTH*2,height*2,2);
        HudStyle.panel(CANVAS,WIDTH,height,accent,"clock");
        for(int i=0;i<rows;i++) CANVAS.round(7,HEADER_HEIGHT+i*ROW_HEIGHT+1,18,18,4,0x11ffffff);
        for(int i=1;i<rows;i++)
            CANVAS.round(8,HEADER_HEIGHT+i*ROW_HEIGHT-1,WIDTH-16,1,.5f,0x20ffffff);
        CANVAS.end();
        TEXTURE.upload();
        textureKey=key;
    }

    private static String formatTime(long nanos) {
        long tenths=Math.max(0,(nanos+99_999_999L)/100_000_000L);
        if(tenths>=600) return tenths/600+"m "+String.format(Locale.ROOT,"%02d",tenths/10%60)+"s";
        return String.format(Locale.ROOT,"%d.%ds",tenths/10,tenths%10);
    }

    static void closePreview() {
        TEXTURE.close();
        textureKey="";
    }
}
