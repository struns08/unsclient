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
    // SkyBlock often puts the ability name and its RIGHT CLICK hint on separate lore lines.
    private static final Pattern ABILITY=Pattern.compile("^(?:⦾\\s*)?Ability:.*$",Pattern.CASE_INSENSITIVE);
    private static final Pattern COOLDOWN=Pattern.compile("^Cooldown:\\s*([0-9]+(?:\\.[0-9]+)?)s$",Pattern.CASE_INSENSITIVE);
    private static final Pattern COOLDOWN_MESSAGE=Pattern.compile("(?i)^This ability is on cooldown for ([0-9]+(?:\\.[0-9]+)?)s\\.?$");
    private static final Pattern MINING_ABILITY=Pattern.compile("(?i)\\b(Pickobulus|Mining Speed Boost|Maniac Miner)\\b");
    private static final DashboardTexture TEXTURE=new DashboardTexture("ability_cooldowns");
    private static final SmoothCanvas CANVAS=new SmoothCanvas();
    private static ItemCooldowns tracked;
    private static String textureKey="";
    private static String lastUsedKey="";
    private static long lastUsedAt;
    private static boolean lastUsedPickobulus,pickobulusTracked;
    private static String pickobulusKey="";
    private static long pickobulusDeadline;

    private record Entry(ItemStack stack,long remainingNanos) {}

    private AbilityCooldownHud() {}

    static int previewHeight() { return panelHeight(2); }

    static void tick(Minecraft client) {
        ItemCooldowns current=client.player==null?null:client.player.getCooldowns();
        if(current!=tracked) {
            COOLDOWN_TICKS.clear();
            LORE_DEADLINES.clear();
            tracked=current;
            lastUsedKey="";
            lastUsedAt=0;
            lastUsedPickobulus=false;pickobulusTracked=false;pickobulusKey="";pickobulusDeadline=0;
        }
        long now=System.nanoTime();
        if(pickobulusTracked && now>=pickobulusDeadline && client.player!=null) {
            boolean vanillaActive=false;
            var inventory=client.player.getInventory();
            for(int i=0;i<inventory.getContainerSize();i++) {
                ItemStack stack=inventory.getItem(i);
                if(!stack.isEmpty() && itemKey(stack).equals(pickobulusKey) && current.isOnCooldown(stack)) {
                    vanillaActive=true;break;
                }
            }
            if(!vanillaActive) {
                pickobulusTracked=false;
                AbilityReady.ready("Pickobulus");
            }
        }
        LORE_DEADLINES.entrySet().removeIf(entry->entry.getValue()<=now);
    }

    static void itemUsed(ItemStack stack) {
        var client=Minecraft.getInstance();
        if(client.player==null || !SkyblockContext.onSkyblock(client)) return;
        long duration=cooldownDuration(stack);
        String key=itemKey(stack);
        long now=System.nanoTime();
        lastUsedKey=key;
        lastUsedAt=now;
        lastUsedPickobulus=hasPickobulus(stack,client);
        if(client.player.getCooldowns().isOnCooldown(stack)) return;
        if(lastUsedPickobulus && pickobulusTracked && key.equals(pickobulusKey) && now<pickobulusDeadline) return;
        if(LORE_DEADLINES.getOrDefault(key,0L)>now) return;
        if(duration<=0) return;
        LORE_DEADLINES.put(key,now+duration);
        if(lastUsedPickobulus) trackPickobulus(key,now+duration);
    }

    private static boolean hasPickobulus(ItemStack stack,Minecraft client) {
        var lore=stack.get(DataComponents.LORE);
        if(lore!=null) for(var line:lore.lines())
            if(line.getString().replaceAll("§.","").toLowerCase(Locale.ROOT).contains("pickobulus")) return true;
        String id=tech.thatgravyboat.skyblockapi.utils.extentions.ItemStackExtensionsKt.getSkyBlockId(stack);
        if(id==null || !id.toUpperCase(Locale.ROOT).contains("DRILL")) return false;
        return SkyblockContext.tabLines(client).stream().anyMatch(line->line.strip().startsWith("Pickobulus:"));
    }
    private static void trackPickobulus(String key,long deadline) {
        if(!pickobulusTracked) AbilityReady.pickobulusCoolingDown();
        pickobulusTracked=true;pickobulusKey=key;pickobulusDeadline=deadline;
    }

    static void chat(String raw) {
        if(lastUsedKey.isEmpty() || System.nanoTime()-lastUsedAt>2_000_000_000L) return;
        Matcher matcher=COOLDOWN_MESSAGE.matcher(raw.replaceAll("§.","").strip());
        if(!matcher.matches()) return;
        try {
            long remaining=(long)(Double.parseDouble(matcher.group(1))*1_000_000_000L);
            if(remaining>0) {
                long deadline=System.nanoTime()+remaining;
                LORE_DEADLINES.put(lastUsedKey,deadline);
                if(lastUsedPickobulus) trackPickobulus(lastUsedKey,deadline);
            }
        } catch(NumberFormatException ignored) {}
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
        if(lastUsedPickobulus && System.nanoTime()-lastUsedAt<2_000_000_000L
                && client.player.getCooldowns().getCooldownGroup(client.player.getMainHandItem()).equals(group))
            trackPickobulus(lastUsedKey,System.nanoTime()+durationTicks*NANOS_PER_TICK);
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
        for(int i=0;i<inventory.getContainerSize();i++) {
            ItemStack stack=inventory.getItem(i);
            if(stack.isEmpty()) continue;
            Identifier group=cooldowns.getCooldownGroup(stack);
            boolean vanillaCooldown=cooldowns.isOnCooldown(stack);
            String key=itemKey(stack);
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
        String key=height+"|"+rows+"|"+accent;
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
