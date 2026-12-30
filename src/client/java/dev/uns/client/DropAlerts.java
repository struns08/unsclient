package dev.uns.client;

import java.util.Locale;
import java.util.regex.Pattern;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.world.item.ItemStack;

/** Filters SkyBlock drop messages and forwards accepted alerts to the shared notification HUD. */
public final class DropAlerts {
    private static final Pattern DROP=Pattern.compile("^(RARE|VERY RARE|CRAZY RARE|INSANE) (DROP|REWARD)!\\s*(.+)$");
    private static final Pattern PET=Pattern.compile("^(PET DROP|RARE CROP)!\\s*(.+)$");
    private static final Pattern QUANTITY_PREFIX=Pattern.compile("^(\\d[\\d,]*)\\s*[x×]\\s+",Pattern.CASE_INSENSITIVE);
    private static final Pattern QUANTITY_SUFFIX=Pattern.compile("\\s+[x×]\\s*(\\d[\\d,]*)$",Pattern.CASE_INSENSITIVE);
    private static final Pattern DROP_BONUS=Pattern.compile("\\s*\\([^)]*(?:magic find|pet luck)[^)]*\\)\\s*$",Pattern.CASE_INSENSITIVE);

    private DropAlerts() {}

    public static void chat(Component message,boolean overlay) {
        var client=Minecraft.getInstance();
        if(overlay || !SkyblockContext.onSkyblock(client)) return;
        RareDropLog.chat(message);
        if(!UnsClient.STATS.flag("dropAlerts",false)) return;
        String raw=message.getString().replaceAll("§.","").strip();
        var match=DROP.matcher(raw);
        if(match.matches()) {
            if(match.group(2).equals("REWARD") && (client.player==null ||
                !match.group(3).contains(client.getUser().getName()+" found "))) return;
            int rarity=switch(match.group(1)) {
                case "RARE" -> 0;
                case "VERY RARE" -> 1;
                case "CRAZY RARE" -> 2;
                default -> 3;
            };
            if(!passesFilters(rarity,match.group(3))) return;
        } else {
            var other=PET.matcher(raw);
            if(!other.matches() || !passesFilters(0,other.group(2))) return;
        }
        if(!UnsClient.STATS.flag("dropCard",true)) return;
        int duration=(UnsClient.STATS.option("dropDuration",1,4)+1)*1000;
        String detail=raw.substring(raw.indexOf('!')+1).strip();
        String rewardPrefix=client.getUser().getName()+" found ";
        if(detail.startsWith(rewardPrefix)) detail=detail.substring(rewardPrefix.length()).strip();
        String bonus="";
        var bonusMatcher=DROP_BONUS.matcher(detail);
        if(bonusMatcher.find()) { bonus=detail.substring(bonusMatcher.start()); detail=detail.substring(0,bonusMatcher.start()).strip(); }
        if(detail.startsWith("(") && detail.endsWith(")")) detail=detail.substring(1,detail.length()-1).strip();
        long amount=1;
        var prefix=QUANTITY_PREFIX.matcher(detail);
        var suffix=QUANTITY_SUFFIX.matcher(detail);
        boolean counted=false;
        try {
            if(prefix.find()) { amount=Long.parseLong(prefix.group(1).replace(",","")); detail=detail.substring(prefix.end()).strip(); counted=true; }
            else if(suffix.find()) { amount=Long.parseLong(suffix.group(1).replace(",","")); detail=detail.substring(0,suffix.start()).strip(); counted=true; }
        } catch(NumberFormatException ignored) { amount=1; }
        String key=detail.toLowerCase(Locale.ROOT);
        Component display=counted?Component.literal(raw.substring(0,raw.indexOf('!')+1)+" "+detail+bonus):message.copy();
        ItemStack item=itemStack(message,detail);
        if(UnsClient.STATS.option("dropDisplayMode",0,2)==1) {
            NotificationHud.clearDrops();
            RareDropTitle.show(key,detail,item,Math.max(1,amount),duration,DropRecordRules.magicFind(raw));
        } else {
            RareDropTitle.clear();NotificationHud.showDrop(display,item,duration,key,Math.max(1,amount));
        }
        if(UnsClient.STATS.flag("dropSound",true)) playSound();
    }

    private static boolean passesFilters(int rarity,String item) {
        if(rarity<UnsClient.STATS.option("dropMinimumRarity",0,4)) return false;
        String normalized=item.toLowerCase(Locale.ROOT);
        for(String ignored:UnsClient.STATS.textOption("dropIgnoreItems","").split(",")) {
            String name=ignored.strip().toLowerCase(Locale.ROOT);
            if(!name.isEmpty() && normalized.contains(name)) return false;
        }
        return true;
    }

    static ItemStack itemStack(Component message,String detail) {
        ItemStack[] found={ItemStack.EMPTY};
        message.visit((style,part)->{
            if(found[0].isEmpty() && style.getHoverEvent() instanceof HoverEvent.ShowItem item)
                found[0]=item.item().create();
            return java.util.Optional.empty();
        },net.minecraft.network.chat.Style.EMPTY);
        if(!found[0].isEmpty()) return found[0];
        String id=tech.thatgravyboat.skyblockapi.api.repo.apis.SkyBlockItemsRepo.INSTANCE.getIdByName(detail);
        if(id!=null && !id.isBlank()) {
            ItemStack item=tech.thatgravyboat.skyblockapi.api.repo.apis.SkyBlockItemsRepo.INSTANCE.getItemStackOrDefault(id);
            if(!item.isEmpty()) return item;
        }

        String text=message.getString().replaceAll("§.","").strip().toLowerCase(Locale.ROOT);
        int separator=text.indexOf('!');
        if(separator>=0) text=text.substring(separator+1).strip();
        ItemStack match=ItemStack.EMPTY;
        int longest=0;
        for(var item:BuiltInRegistries.ITEM) {
            ItemStack candidate=new ItemStack(item);
            String name=candidate.getHoverName().getString().replaceAll("§.","").strip().toLowerCase(Locale.ROOT);
            if(name.length()>longest && text.startsWith(name)
                && (text.length()==name.length() || !Character.isLetterOrDigit(text.charAt(name.length())))) {
                match=candidate;
                longest=name.length();
            }
        }
        return match;
    }

    public static void preview() {
        displayChanged();
        if(UnsClient.STATS.option("dropDisplayMode",0,2)==1) {
            UnsClient.STATS.setFlag("dropCard",true);
            var item=tech.thatgravyboat.skyblockapi.api.repo.apis.SkyBlockItemsRepo.INSTANCE.getItemStackOrDefault("GLACITE_JEWEL");
            RareDropTitle.show("preview","Glacite Jewel",item,2,(UnsClient.STATS.option("dropDuration",1,4)+1)*1000,"+123% Magic Find");
        } else NotificationHud.preview();
        if(UnsClient.STATS.flag("dropSound",true)) playSound();
    }

    private static void playSound() {
        Minecraft.getInstance().getSoundManager().play(net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(
            net.minecraft.sounds.SoundEvents.AMETHYST_BLOCK_CHIME,1f,0.75f));
    }

    public static void render(GuiGraphicsExtractor graphics,DeltaTracker delta) {
        NotificationHud.render(graphics,delta);
        RareDropTitle.render(graphics);
    }
    static void displayChanged() {RareDropTitle.clear();NotificationHud.clearDrops();NotificationHud.closePreview();}

    static int previewWidth() { return NotificationHud.previewWidth(); }
    static int previewHeight() { return NotificationHud.previewHeight(); }
    static void renderPreview(GuiGraphicsExtractor graphics,HudLayout.Bounds bounds) {
        NotificationHud.renderPreview(graphics,bounds);
    }
    static void closePreview() { NotificationHud.closePreview(); }
}
