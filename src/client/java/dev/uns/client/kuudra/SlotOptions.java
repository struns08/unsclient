package dev.uns.client.kuudra;

import java.util.*;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import dev.uns.client.kuudra.KuudraCompat.RenderColor;

/** Per-screen slot overrides, discarded whenever contents or screen change. */
public final class SlotOptions {
    public static final ItemStack BACKGROUND=new ItemStack(Items.STAINED_GLASS_PANE.black());
    public static final Map<Slot,RenderColor> backgrounds=new IdentityHashMap<>();
    public static final Map<Slot,String> counts=new IdentityHashMap<>();
    public static final Set<Slot> disabled=Collections.newSetFromMap(new IdentityHashMap<>());
    public static void setBackground(Slot slot,RenderColor color) {backgrounds.put(slot,color);}
    public static void clearBackground() {backgrounds.clear();}
    public static void setCount(Slot slot,String count) {counts.put(slot,count);}
    public static void setDisabled(Slot slot,boolean value) {if(value) disabled.add(slot);else disabled.remove(slot);}
    public static void setSpoofed(Slot slot,ItemStack item) { /* Draw a background pane without mutating the server's stack. */ }
    public static void clear() {backgrounds.clear();counts.clear();disabled.clear();}
}
