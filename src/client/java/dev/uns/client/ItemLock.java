package dev.uns.client;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.ChatFormatting;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.core.component.DataComponents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

/** Protects SkyBlock items from accidental dropping, keyed by their Hypixel item UUID. */
public final class ItemLock {
    private static final String STORAGE_KEY="protectedItemUuids";
    static KeyMapping key;

    static void init() {
        var category=KeyMapping.Category.register(Identifier.fromNamespaceAndPath("uns","utility"));
        key=KeyMappingHelper.registerKeyMapping(new KeyMapping("key.uns.item_lock",InputConstants.KEY_V,category));
    }

    static void tick(Minecraft client) {
        if(!UnsClient.STATS.flag("itemLock",false)) return;
        while(key.consumeClick()) toggleHeld(client.player);
    }

    private static Set<String> protectedIds() {
        String value=UnsClient.STATS.textOption(STORAGE_KEY,"").strip();
        if(value.isEmpty()) return new HashSet<>();
        return new HashSet<>(Arrays.asList(value.split(",")));
    }

    private static void save(Set<String> ids) {
        UnsClient.STATS.setTextOption(STORAGE_KEY,String.join(",",ids));
        UnsClient.STATS.save();
    }

    public static boolean isProtected(ItemStack stack) {
        if(!UnsClient.STATS.flag("itemLock",false) || stack==null || stack.isEmpty()) return false;
        String id=itemUuid(stack);
        return !id.isEmpty() && protectedIds().contains(id);
    }

    private static String itemUuid(ItemStack stack) {
        var custom=stack.get(DataComponents.CUSTOM_DATA);
        return custom==null?"":custom.copyTag().getStringOr("uuid","");
    }

    private static void toggleHeld(Player player) {
        if(player==null) return;
        ItemStack held=player.getMainHandItem();
        if(held.isEmpty()) {
            player.sendSystemMessage(ChatMessages.message("Hold an item to lock it."));
            return;
        }
        String id=itemUuid(held);
        if(id.isEmpty()) {
            player.sendSystemMessage(ChatMessages.message("This item has no unique ID and cannot be locked."));
            return;
        }
        Set<String> ids=protectedIds();
        boolean removed=!ids.add(id);
        if(removed) ids.remove(id);
        save(ids);
        player.sendSystemMessage(ChatMessages.prefix().append(Component.literal(
            (removed?"Unlocked ":"Locked ")+held.getHoverName().getString()).withStyle(removed?ChatFormatting.GRAY:ChatFormatting.GREEN)));
    }

    public static boolean blockContainerDrop(Slot slot,int slotId,ContainerInput input,ItemStack carried) {
        if(!UnsClient.STATS.flag("itemLock",false) || input!=ContainerInput.THROW) return false;
        if(slot!=null && isProtected(slot.getItem())) return true;
        return slotId==-999 && isProtected(carried);
    }

    public static void drawSlot(GuiGraphicsExtractor g,Slot slot,int x,int y) {
        if(!UnsClient.STATS.flag("itemLock",false) || !isProtected(slot.getItem())) return;
        drawMark(g,x+14,y+1);
    }

    static void renderHotbar(GuiGraphicsExtractor g,DeltaTracker delta) {
        if(!UnsClient.STATS.flag("itemLock",false)) return;
        Minecraft client=Minecraft.getInstance();
        if(client.player==null || client.gui.screen()!=null) return;
        int left=g.guiWidth()/2-91,top=g.guiHeight()-19;
        for(int i=0;i<9;i++) if(isProtected(client.player.getInventory().getItem(i)))
            drawMark(g,left+i*20+13,top+1);
    }

    private static void drawMark(GuiGraphicsExtractor g,int x,int y) {
        int gold=0xffffd45c,shadow=0xe0000000;
        g.fill(x-1,y-1,x+7,y+7,shadow);
        g.fill(x+1,y+3,x+5,y+6,gold);
        g.fill(x+2,y+1,x+4,y+3,gold);
        g.fill(x+2,y+4,x+3,y+5,0xff493612);
    }

    private ItemLock() {}
}
