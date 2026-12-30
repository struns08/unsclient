package dev.uns.client;

import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import tech.thatgravyboat.skyblockapi.api.repo.apis.SkyBlockEnchantmentsRepo;

/** Adapts SkyHanni's hide-description-only behavior; books retain their descriptions. */
final class EnchantDescriptionHider {
    private record Cache(List<Component> before,Set<String> enchants,List<Component> after) {}
    private static volatile Cache cache;
    static void modify(ItemStack stack,List<Component> lines) {
        if(!UnsClient.STATS.flag("hideEnchantDescriptions",false) || stack.is(Items.ENCHANTED_BOOK)
                || !SkyblockContext.onSkyblock(Minecraft.getInstance())) return;
        var custom=stack.get(DataComponents.CUSTOM_DATA);
        List<String> plain=lines.stream().map(line->EnchantDescriptionRules.normalize(line.getString())).toList();
        Set<String> enchants=new HashSet<>();
        if(custom!=null) enchants.addAll(custom.copyTag().getCompoundOrEmpty("enchantments").keySet());
        // Recipe / other inventory previews can retain lore while omitting
        // ExtraAttributes. Confirm enchant names with the synced repository.
        enchants.addAll(EnchantDescriptionRules.recognizedEnchants(plain,
            name->SkyBlockEnchantmentsRepo.INSTANCE.getFromName(name)!=null));
        if(enchants.isEmpty()) return;
        Cache previous=cache;
        if(previous!=null && previous.before().equals(lines) && previous.enchants().equals(enchants)) {
            lines.clear();lines.addAll(previous.after());return;
        }
        List<Component> before=List.copyOf(lines);
        boolean[] remove=EnchantDescriptionRules.descriptions(plain,enchants);
        List<Component> cleaned=new ArrayList<>();
        for(int i=0;i<lines.size();i++) if(!remove[i]) cleaned.add(lines.get(i));
        List<Component> after=List.copyOf(cleaned);
        cache=new Cache(before,Set.copyOf(enchants),after);
        lines.clear();lines.addAll(after);
    }
    private EnchantDescriptionHider() {}
}
