package dev.uns.client.dungeon;

import static dev.uns.client.DungeonTools.*;
import static dev.uns.client.dungeon.DungeonManager.*;

import java.util.*;
import java.util.regex.Pattern;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.inventory.ChestMenu;

import tech.thatgravyboat.skyblockapi.api.profile.items.museum.MuseumAPI;
import tech.thatgravyboat.skyblockapi.api.remote.hypixel.pricing.BazaarAPI;
import tech.thatgravyboat.skyblockapi.api.remote.hypixel.pricing.Pricing;
import tech.thatgravyboat.skyblockapi.api.repo.apis.SkyBlockItemsRepo;
import tech.thatgravyboat.skyblockapi.utils.extentions.ItemStackExtensionsKt;

/** A missing quote never counts as a known zero-value item. */
final class DungeonLoot {
    static final Pattern CHEST=Pattern.compile("(?:Wood|Gold|Diamond|Emerald|Obsidian|Bedrock)(?: Chest)?");
    private static final Pattern COINS=Pattern.compile("([\\d,]{1,18}) Coins",Pattern.CASE_INSENSITIVE);
    private static final Pattern AMOUNT=Pattern.compile("(.+?) [x×]([\\d,]{1,8})");
    private static final Pattern ENCHANT=Pattern.compile("(?:Enchanted Book \\()?([A-Za-z -]+) ([IVX]+)\\)?");
    private static final Set<String> TRASH=Set.of("DEFUSE_KIT","TRAINING_WEIGHTS","DUNGEON_LORE_PAPER","REVIVE_STONE");
    static final List<String> ROMAN=List.of("","I","II","III","IV","V","VI","VII","VIII","IX","X");
    double value,cost;
    boolean missing,rerolled;
    int rewards;
    private static double price(String key) {
        if(key==null || key.isBlank()) return 0;
        var product=BazaarAPI.INSTANCE.getProduct(key);
        if(product!=null) return number("price",0,2)==0?product.getSellPrice():product.getBuyPrice();
        return Pricing.INSTANCE.getPrice(key);
    }
    private static String apiId(ItemStack item) {
        String key=ItemStackExtensionsKt.getApiId(item);
        return key==null || key.isBlank()?id(item):key;
    }
    static boolean sellable(ItemStack item,String name) {
        return TRASH.contains(id(item)) || id(item).equals("POTION") && name.contains("Healing VIII Splash Potion");
    }
    static boolean salvage(ItemStack item,String lore) {
        if(!lore.matches("(?s).*DUNGEON(?! ITEM).*") || lore.contains("✪") || item.getHoverName().getString().contains("✪")) return false;
        String key=apiId(item);
        double unit=price(key);
        if(!(unit>0 && unit<100000)) return false;
        return !on("onlyHighlightDonatedItems") || MuseumAPI.INSTANCE.getAllItems().stream().anyMatch(d->id(d).equals(id(item)));
    }
    private void add(String name,String key,int count) {
        var amount=AMOUNT.matcher(name);
        if(amount.matches()) {
            name=amount.group(1);
            String n=amount.group(2).replace(",","");
            if(!n.isEmpty()) count=Integer.parseInt(n);
        }
        if(name.endsWith(" Essence")) {
            if(!on("dungeonChestProfit.includeEssence")) return;
            key="ESSENCE_"+name.substring(0,name.length()-8).toUpperCase(Locale.ROOT);
        }
        if(key==null || key.isBlank() || key.equals("ENCHANTED_BOOK")) {
            var ench=ENCHANT.matcher(name);
            if(ench.matches() && ROMAN.contains(ench.group(2))) {
                String enchant="ENCHANTMENT_"+ench.group(1).toUpperCase(Locale.ROOT).replace(' ','_')+"_"+ROMAN.indexOf(ench.group(2));
                if(BazaarAPI.INSTANCE.getProduct(enchant)!=null) key=enchant;
            }
            if(key==null || key.isBlank() || key.equals("ENCHANTED_BOOK")) key=SkyBlockItemsRepo.INSTANCE.getIdByName(name);
        }
        rewards++;
        if(key!=null && key.startsWith("DUNGEON_DISC_")) return;
        double unit=price(key);
        if(unit<=0) missing=true;else value+=unit*count;
    }
    private void read(String lore,boolean contents) {
        boolean inside=false;
        for(String line:lore.split("\n")) {
            line=line.strip();
            if(line.contains("Contents") && contents) {inside=true;continue;}
            if(line.isEmpty() || line.startsWith("Cost")) inside=false;
            if(line.contains("You already rerolled a chest!") || line.contains("Kismet Feather") && contents) rerolled=true;
            var coins=COINS.matcher(line);
            if(coins.matches()) {
                String n=coins.group(1).replace(",","");
                if(!n.isEmpty()) cost=Double.parseDouble(n);
                inside=false;
            } else if(inside) add(line.replaceFirst("^[•-] *",""),"",1);
        }
    }
    static DungeonLoot croesus(String lore) {
        var result=new DungeonLoot();result.read(lore,true);result.finish();return result;
    }
    static DungeonLoot chest(ChestMenu menu) {
        var result=new DungeonLoot();
        for(int i=0;i<menu.getRowCount()*9;i++) {
            var stack=menu.getSlot(i).getItem();
            if(stack.isEmpty()) continue;
            String name=clean(stack.getHoverName().getString());
            if(name.contains("Open Reward Chest") || name.contains("Reroll Chest") || i==31 || i==50) {
                result.read(DungeonMenus.lore(stack),false);
            } else if(!name.isBlank() && i<27 && !name.equals("Close") && !name.contains("Go Back")) {
                result.add(name,apiId(stack),stack.getCount());
            }
        }
        result.finish();return result;
    }
    private void finish() {
        if(rerolled && on("dungeonChestProfit.includeKismet")) {
            double k=price("KISMET_FEATHER");
            if(k<=0) missing=true;else cost+=k;
        }
    }
    double profit() {return value-cost;}
    int tint() {
        if(missing || rewards==0) return color("unknownColor",1);
        if(Math.abs(profit())<=1000*number("neutral",1,101)) return 0xffdddddd;
        return profit()>0?color("profitColor",5):color("lossColor",2);
    }
    String summary() {
        return (missing || rewards==0?"? ":"")+String.format(Locale.ROOT,"%+,.0f",profit());
    }
}
