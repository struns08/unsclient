package dev.uns.client;

import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;

/** Highlights claimable commissions without changing their items or handling clicks. */
public final class CommissionHighlight {
    private CommissionHighlight() {}

    public static void draw(GuiGraphicsExtractor graphics,AbstractContainerScreen<?> screen,Slot slot) {
        if(!UnsClient.STATS.flag("commissionHighlight",false) || !SkyblockContext.onSkyblock(Minecraft.getInstance())
                || slot.container instanceof Inventory || !slot.hasItem()) return;
        String title=screen.getTitle().getString().replaceAll("§.","").strip();
        if(!title.equalsIgnoreCase("Commissions") && !title.toLowerCase(Locale.ROOT).contains("emissary")) return;
        var lore=slot.getItem().get(DataComponents.LORE);
        if(lore==null) return;
        for(var line:lore.lines()) {
            String text=line.getString().replaceAll("§.","").strip().toUpperCase(Locale.ROOT);
            if(text.contains("COMPLETED") || text.contains("CLICK TO CLAIM REWARDS")) {
                graphics.fill(slot.x,slot.y,slot.x+16,slot.y+16,0x8840ff59);
                return;
            }
        }
    }
}
