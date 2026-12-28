package dev.uns.client;

import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import tech.thatgravyboat.skyblockapi.api.remote.hypixel.itemdata.ItemData;
import tech.thatgravyboat.skyblockapi.api.remote.hypixel.pricing.BazaarAPI;
import tech.thatgravyboat.skyblockapi.utils.extentions.ItemStackExtensionsKt;

/** Adds synced prices and museum information without changing the item's server lore. */
final class ItemInfoTooltips {
    static final int MODULE=84;
    static boolean enabled() {return UnsClient.STATS.flag("itemPriceTooltips",true);}
    static void modify(ItemStack stack,List<Component> lines) {
        if(!enabled() || stack.isEmpty() || !SkyblockContext.onSkyblock(Minecraft.getInstance())) return;
        boolean buy=UnsClient.STATS.flag("itemPriceBazaarBuy",false);
        boolean sell=UnsClient.STATS.flag("itemPriceBazaarSell",false);
        boolean npc=UnsClient.STATS.flag("itemPriceNpcSell",true);
        boolean museum=UnsClient.STATS.flag("itemInfoMuseum",true);
        if(!buy && !sell && !npc && !museum) return;
        String id=ItemStackExtensionsKt.getApiId(stack);
        if(id==null || id.isBlank()) return;
        var added=new ArrayList<Component>(4);
        if(buy || sell) {
            var product=BazaarAPI.INSTANCE.getProduct(id);
            if(product!=null) {
                if(buy) add(added,lines,"Bazaar Buy",product.getBuyPrice());
                if(sell) add(added,lines,"Bazaar Sell",product.getSellPrice());
            }
        }
        if(npc) {
            Float value=ItemData.INSTANCE.getNpcSellPrice(id);
            if(value!=null) add(added,lines,"NPC Sell",value.doubleValue());
        }
        if(museum) {
            var data=stack.get(DataComponents.CUSTOM_DATA);
            String museumId=data==null?id:data.copyTag().getStringOr("id",id);
            var status=MuseumItemInfo.status(museumId);
            if(status!=null && lines.stream().noneMatch(line->line.getString().replaceAll("§.","").strip().startsWith("Museum:"))) {
                added.add(Component.empty()
                    .append(Component.literal("Museum: ").withStyle(ChatFormatting.GRAY).withStyle(style->style.withBold(false)))
                    .append(Component.literal(status.label).withStyle(status.color).withStyle(style->style.withBold(false))));
            }
        }
        if(added.isEmpty()) return;
        if(!lines.isEmpty() && !lines.getLast().getString().isBlank()) lines.add(Component.empty());
        lines.addAll(added);
    }
    private static void add(List<Component> added,List<Component> lines,String label,double value) {
        // Missing / empty-market quotes must not look like real zero-coin prices.
        if(!Double.isFinite(value) || value<=0) return;
        if(lines.stream().anyMatch(line->line.getString().replaceAll("§.","").strip().startsWith(label+":"))) return;
        var format=new DecimalFormat("#,##0.##",DecimalFormatSymbols.getInstance(Locale.US));
        added.add(Component.empty()
            .append(Component.literal(label+": ").withStyle(ChatFormatting.GRAY).withStyle(style->style.withBold(false)))
            .append(Component.literal(format.format(value)+" coins").withStyle(ChatFormatting.GOLD).withStyle(style->style.withBold(false))));
    }
    private ItemInfoTooltips() {}
}
