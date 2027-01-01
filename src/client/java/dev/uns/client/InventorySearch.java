package dev.uns.client;

import com.mojang.blaze3d.platform.InputConstants;
import dev.uns.client.mixin.ContainerSlotClickAccessor;
import dev.uns.client.mixin.ScreenWidgetAccessor;
import java.text.Normalizer;
import java.util.*;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenKeyboardEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;

/** Search the items currently in the player's inventory; never sends a command or moves an item. */
public final class InventorySearch {
    private static Session active;
    private static boolean consumeRelease;
    private record Match(Component name,ItemLore lore,boolean matches) {}
    static boolean enabled() {return UnsClient.STATS.flag("itemSearch",true)&&UnsClient.STATS.flag("inventoryItemSearch",true);}
    static String normalize(String text) {
        return Normalizer.normalize(text.replaceAll("§.",""),Normalizer.Form.NFKC).strip().toLowerCase(Locale.ROOT).replaceAll("\\s+"," ");
    }
    static boolean matches(String query,String text) {
        if(query.isBlank())return false;
        String plain=normalize(text);
        for(String word:normalize(query).split(" "))if(!plain.contains(word))return false;
        return true;
    }
    static void init() {
        ScreenEvents.AFTER_INIT.register((mc,screen,w,h)->{
            if(!(screen instanceof InventoryScreen inventory)) return;
            var session=new Session(inventory);active=session;
            ((ScreenWidgetAccessor)screen).uns$addRenderableWidget(session.input);
            ((ScreenWidgetAccessor)screen).uns$addRenderableWidget(session.clear);
            ScreenEvents.beforeExtract(screen).register((s,g,mx,my,delta)->{active=session;session.layout();});
            ScreenEvents.remove(screen).register(s->{if(active==session)active=null;});
            ScreenKeyboardEvents.allowKeyPress(screen).register((s,event)->{
                if(!session.available()||!session.input.isFocused())return true;
                if(event.key()==InputConstants.KEY_ESCAPE) session.unfocus();
                else session.input.keyPressed(event);
                // In particular, E is text while focused, not the close-inventory shortcut.
                return false;
            });
            ScreenKeyboardEvents.allowCharType(screen).register((s,event)->{
                if(!session.available()||!session.input.isFocused())return true;
                session.input.charTyped(event);return false;
            });
        });
    }
    /** Handle the bar before vanilla treats clicks below the container as item drops. */
    public static boolean mouseButton(Screen screen,MouseButtonEvent event,int action) {
        if(event.button()!=InputConstants.MOUSE_BUTTON_LEFT)return false;
        if(consumeRelease&&action==InputConstants.RELEASE) {consumeRelease=false;return true;}
        if(action!=InputConstants.PRESS||active==null||screen!=active.screen||!active.available())return false;
        var session=active;session.layout();
        if(session.input.isMouseOver(event.x(),event.y())) {
            session.input.mouseClicked(event,false);session.input.setFocused(true);session.screen.setFocused(session.input);
            consumeRelease=true;return true;
        }
        if(session.clear.isMouseOver(event.x(),event.y())) {
            session.input.setValue("");session.input.setFocused(true);session.screen.setFocused(session.input);
            consumeRelease=true;return true;
        }
        session.unfocus();return false;
    }
    public static void drawSlot(GuiGraphicsExtractor g,AbstractContainerScreen<?> screen,Slot slot) {
        if(active==null||active.screen!=screen||active.query.isBlank()||!active.available()||!slot.hasItem()||!active.match(slot.getItem()))return;
        int x=slot.x,y=slot.y;
        g.fill(x,y,x+16,y+16,0x5533ff55);
        g.fill(x-1,y-1,x+17,y,0xff55ff55);g.fill(x-1,y+16,x+17,y+17,0xff55ff55);
        g.fill(x-1,y,x,y+16,0xff55ff55);g.fill(x+16,y,x+17,y+16,0xff55ff55);
    }
    private static final class Session {
        final InventoryScreen screen;
        final EditBox input;
        final Button clear;
        final Map<ItemStack,Match> cache=new WeakHashMap<>();
        String query="";
        Session(InventoryScreen screen) {
            this.screen=screen;
            input=new EditBox(Minecraft.getInstance().font,0,0,152,18,Component.literal("Inventory item search"));
            input.setHint(Component.literal("Search items..."));input.setMaxLength(80);
            input.setResponder(value->{query=normalize(value);cache.clear();});
            clear=Button.builder(Component.literal("×"),b->input.setValue("")).bounds(0,0,20,18).build();
            clear.setTooltip(Tooltip.create(Component.literal("Clear inventory search")));layout();
        }
        boolean available() {return active==this&&enabled()&&Minecraft.getInstance().gui.screen()==screen&&SkyblockContext.onSkyblock(Minecraft.getInstance());}
        void unfocus() {input.setFocused(false);if(screen.getFocused()==input)screen.setFocused(null);}
        void layout() {
            var a=(ContainerSlotClickAccessor)screen;
            int width=Math.min(a.uns$imageWidth(),screen.width-8),x=Math.clamp(a.uns$leftPos(),4,screen.width-width-4);
            int y=Math.clamp(a.uns$topPos()+a.uns$imageHeight()+4,4,screen.height-22);
            input.setX(x);input.setY(y);input.setWidth(width-24);
            clear.setX(x+width-20);clear.setY(y);
            input.visible=input.active=clear.visible=clear.active=available();
            if(!input.visible)unfocus();
        }
        boolean match(ItemStack stack) {
            var name=stack.getHoverName();var lore=stack.get(DataComponents.LORE);var last=cache.get(stack);
            if(last!=null&&last.name==name&&last.lore==lore)return last.matches;
            var text=new StringBuilder(name.getString());
            if(lore!=null)for(var line:lore.lines())text.append(' ').append(line.getString());
            boolean result=matches(query,text.toString());cache.put(stack,new Match(name,lore,result));return result;
        }
    }
    private InventorySearch() {}
}
