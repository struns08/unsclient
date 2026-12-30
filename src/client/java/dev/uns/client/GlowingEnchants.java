package dev.uns.client;

import dev.vy.betterpv.client.gui.inventories.EnchantTooltip;
import java.util.List;
import java.util.regex.Pattern;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

/** Reuses the bundled profile viewer's enchant table and animated formatter. */
final class GlowingEnchants {
    static final int MODULE=102;
    private static final Pattern ENCHANT=Pattern.compile("^[A-Za-z][A-Za-z '\\-]* (?:[IVX]+|[0-9]{1,2})$");
    static boolean enabled() {return UnsClient.STATS.flag("glowingEnchants",true);}
    static void modify(ItemStack stack,List<Component> lines) {
        if(!enabled() || stack.isEmpty() || !SkyblockContext.onSkyblock(Minecraft.getInstance())) return;
        // Leave the item's name untouched. Restrict rewrites to complete enchant
        // rows so descriptions, stats, prices and other menu lore retain styles.
        for(int i=1;i<lines.size();i++) lines.set(i,recolor(lines.get(i)));
    }
    static Component recolor(Component original) {
        String plain=ChatFormatting.stripFormatting(original.getString());
        if(plain==null || plain.isBlank() || plain.length()>1024) return original;
        for(String part:plain.split(",",-1)) if(!ENCHANT.matcher(part.strip()).matches()) return original;
        Component input=Component.literal(plain);
        Component colored=EnchantTooltip.colorize(input);
        if(colored==input) return original;
        return colored.copy().setStyle(original.getStyle().withBold(false).withItalic(false));
    }
    private GlowingEnchants() {}
}
