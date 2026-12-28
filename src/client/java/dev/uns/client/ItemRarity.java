package dev.uns.client;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import java.util.Locale;
import java.util.regex.Pattern;

/** Rarity backgrounds for inventory slots and the hotbar. */
public final class ItemRarity {
    private static final String[] NAMES={"VERY SPECIAL","SPECIAL","DIVINE","MYTHIC","LEGENDARY",
        "EPIC","RARE","UNCOMMON","COMMON","ULTIMATE","ADMIN"};
    private static final int[] COLORS={0xff5555,0xff5555,0x55ffff,0xff55ff,0xffaa00,
        0xaa00aa,0x5555ff,0x55ff55,0xffffff,0xaa0000,0xaa0000};
    private static final Pattern STORAGE=Pattern.compile("(?i)^(?:(?:large )?chest|ender chest|(?:[a-z]+ )*backpack)(?:\\s*\\([^)]*\\))?$");
    private static int color(ItemStack stack) {
        var lore=stack.get(DataComponents.LORE);
        if(lore!=null) for(var line:lore.lines().reversed()) {
            String s=line.getString().replaceAll("§.","").strip().toUpperCase(Locale.ROOT);
            for(int i=0;i<NAMES.length;i++)
                if(s.matches("^[✦✪➊➋➌➍➎⚚★☆ ]*"+NAMES[i]+"(?:\\s.*|$)")) return COLORS[i];
        }
        var style=stack.get(DataComponents.TOOLTIP_STYLE);
        if(style!=null && style.getNamespace().equals("hypixel")) {
            String s=style.getPath().toUpperCase(Locale.ROOT).replace('_',' ');
            for(int i=0;i<NAMES.length;i++) if(s.equals(NAMES[i])) return COLORS[i];
        }
        return -1;
    }
    private static void drawHighlight(GuiGraphicsExtractor g,int color,int x,int y) {
        int size=Math.round(16*(.5f+.25f*UnsClient.STATS.option("raritySize",2,5)));
        int offset=(16-size)/2;
        x+=offset;y+=offset;
        g.fill(x,y,x+size,y+size,0x55000000|color);
        g.fill(x,y+size-1,x+size,y+size,0x99000000|color);
    }
    public static void draw(GuiGraphicsExtractor g,AbstractContainerScreen<?> screen,Slot slot) {
        if(!UnsClient.STATS.flag("rarity",false) || !SkyblockContext.onSkyblock(net.minecraft.client.Minecraft.getInstance())
            || !slot.hasItem()) return;
        // Include ordinary single/double chests as well as Hypixel storage pages.
        // Player slots remain highlighted in other menus; their buttons stay uncolored.
        boolean playerSlot=slot.container instanceof Inventory;
        boolean storage=STORAGE.matcher(screen.getTitle().getString().replaceAll("§.","").strip()).matches();
        if(!playerSlot && !storage) return;
        int color=color(slot.getItem());
        if(color<0) return;
        drawHighlight(g,color,slot.x,slot.y);
    }
    public static void hotbar(GuiGraphicsExtractor g,ItemStack stack,int x,int y) {
        if(!UnsClient.STATS.flag("rarity",false) || stack.isEmpty()
            || !SkyblockContext.onSkyblock(net.minecraft.client.Minecraft.getInstance())) return;
        int color=color(stack);
        if(color<0) return;
        if (!CustomHotbar.enabled()) {
            drawHighlight(g,color,x,y);
            return;
        }
        // Fit the tint inside the custom slot, including at the largest rarity setting.
        int size = Math.min(20, 14 + 2 * UnsClient.STATS.option("raritySize", 2, 5));
        int left = x + (16 - size) / 2;
        int top = y + (16 - size) / 2;
        int right = left + size;
        int bottom = top + size;
        int tint = 0x42000000 | color;
        g.fill(left + 3, top, right - 3, top + 1, tint);
        g.fill(left + 1, top + 1, right - 1, top + 3, tint);
        g.fill(left, top + 3, right, bottom - 3, tint);
        g.fill(left + 1, bottom - 3, right - 1, bottom - 1, tint);
        g.fill(left + 3, bottom - 1, right - 3, bottom, tint);
    }
    private ItemRarity() {}
}
