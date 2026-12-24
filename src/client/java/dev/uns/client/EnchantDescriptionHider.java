package dev.uns.client;

import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** Adapts SkyHanni's hide-description-only behavior; books retain their descriptions. */
final class EnchantDescriptionHider {
    private static List<Component> before=List.of(),after=List.of();
    private static Set<String> lastEnchants=Set.of();
    static void modify(ItemStack stack,List<Component> lines) {
        if(!UnsClient.STATS.flag("hideEnchantDescriptions",false) || stack.is(Items.ENCHANTED_BOOK)
                || !SkyblockContext.onSkyblock(Minecraft.getInstance())) return;
        var custom=stack.get(DataComponents.CUSTOM_DATA);
        if(custom==null) return;
        Set<String> enchants=custom.copyTag().getCompoundOrEmpty("enchantments").keySet();
        if(enchants.isEmpty()) return;
        if(before.equals(lines) && lastEnchants.equals(enchants)) {
            lines.clear();lines.addAll(after);return;
        }
        before=List.copyOf(lines);lastEnchants=Set.copyOf(enchants);
        List<String> plain=lines.stream().map(line->line.getString().replaceAll("§.","").replace('\u00a0',' ').strip()).toList();
        boolean[] remove=EnchantDescriptionRules.descriptions(plain,enchants);
        List<Component> cleaned=new ArrayList<>();
        for(int i=0;i<lines.size();i++) if(!remove[i]) cleaned.add(lines.get(i));
        after=List.copyOf(cleaned);lines.clear();lines.addAll(after);
    }
    private EnchantDescriptionHider() {}
}
