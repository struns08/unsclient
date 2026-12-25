package dev.uns.client;

import dev.uns.client.mixin.ContainerSlotClickAccessor;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenKeyboardEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/** One pairing gesture per screen. Only completed pairs survive closing the inventory. */
final class SlotSwapping {
    static final String PAIRS="slotSwapping.pairs";
    private final AbstractContainerScreen<?> screen;
    private final ContainerSlotClickAccessor access;
    private final SlotPairs pairs=new SlotPairs(UnsClient.STATS.textOption(PAIRS,""));
    private boolean pressed;

    static boolean enabled() {return UnsClient.STATS.flag("slotSwapping",false);}
    static void install(Screen screen) {
        if(!enabled() || !(screen instanceof AbstractContainerScreen<?> container)
                || screen instanceof CreativeModeInventoryScreen) return;
        var handler=new SlotSwapping(container);
        ScreenKeyboardEvents.allowKeyPress(screen).register((s,event)->{
            if(!UnsClient.slotSwapKey.matches(event)) return true;
            if(handler.pressed) return false;
            handler.pressed=handler.select();
            return !handler.pressed;
        });
        ScreenKeyboardEvents.allowKeyRelease(screen).register((s,event)->{
            if(!handler.pressed || !UnsClient.slotSwapKey.matches(event)) return true;
            handler.pressed=false;
            return false;
        });
        ScreenMouseEvents.allowMouseClick(screen).register((s,event)->handler.click(event));
        ScreenEvents.afterForeground(screen).register((s,g,mx,my,dt)->handler.draw(g));
    }

    private SlotSwapping(AbstractContainerScreen<?> screen) {
        this.screen=screen;
        access=(ContainerSlotClickAccessor)screen;
    }
    private static int id(Slot slot) {
        var player=Minecraft.getInstance().player;
        if(slot==null || player==null || slot.container!=player.getInventory() || !slot.isActive()) return -1;
        int id=slot.getContainerSlot();
        return SlotPairs.valid(id)?id:-1;
    }
    private Slot find(int wanted) {
        if(!SlotPairs.valid(wanted)) return null;
        for(var slot:screen.getMenu().slots) if(id(slot)==wanted) return slot;
        return null;
    }
    private boolean select() {
        int i=id(access.uns$hoveredSlot());
        if(i<0 || !enabled() || !screen.getMenu().getCarried().isEmpty()) return false;
        if(pairs.press(i)) {
            UnsClient.STATS.setTextOption(PAIRS,pairs.save());
            UnsClient.STATS.save();
        }
        return true;
    }
    private boolean click(MouseButtonEvent event) {
        if(!enabled()) return true;
        Slot a=access.uns$hoveredSlot();
        int i=id(a);
        if(i<0 || !screen.getMenu().getCarried().isEmpty()) return true;
        int x=access.uns$leftPos()+a.x,y=access.uns$topPos()+a.y;
        if(event.x()<x-1 || event.x()>=x+17 || event.y()<y-1 || event.y()>=y+17) return true;
        if(!event.hasShiftDown() || event.button()>1)
            return !UnsClient.slotSwapKey.matchesMouse(event) || !select();
        Slot b=find(pairs.partner(i));
        if(b==null) return true;
        var player=Minecraft.getInstance().player;
        if(!player.isSpectator() && screen.getMenu()==player.containerMenu)
            swap(a,b,player,(slot,button,type)->access.uns$slotClicked(slot,slot.index,button,type));
        return false;
    }

    @FunctionalInterface interface Click {void send(Slot slot,int button,ContainerInput type);}
    private static boolean fits(Slot slot,ItemStack stack) {
        return stack.isEmpty() || slot.mayPlace(stack) && stack.getCount()<=slot.getMaxStackSize(stack);
    }
    static void swap(Slot a,Slot b,Player player,Click click) {
        ItemStack first=a.getItem(),second=b.getItem();
        if(a==b || ItemStack.matches(first,second) || !a.mayPickup(player) || !b.mayPickup(player)
                || !fits(a,second) || !fits(b,first)) return;
        int left=a.getContainerSlot(),right=b.getContainerSlot();
        if(Inventory.isHotbarSlot(left)) click.send(b,left,ContainerInput.SWAP);
        else if(Inventory.isHotbarSlot(right)) click.send(a,right,ContainerInput.SWAP);
        else if(ItemStack.isSameItemSameComponents(first,second)) {
            // Pickup would merge equal stackable items. Restore the temporary hotbar slot on the third swap.
            int temp=0;
            for(int i=0;i<Inventory.SELECTION_SIZE;i++) if(player.getInventory().getItem(i).isEmpty()) {temp=i;break;}
            if(!fits(a,player.getInventory().getItem(temp))) return;
            click.send(a,temp,ContainerInput.SWAP);
            click.send(b,temp,ContainerInput.SWAP);
            click.send(a,temp,ContainerInput.SWAP);
        } else {
            boolean both=!second.isEmpty() && !first.isEmpty();
            if(first.isEmpty()) {Slot other=a;a=b;b=other;}
            click.send(a,0,ContainerInput.PICKUP);
            click.send(b,0,ContainerInput.PICKUP);
            if(both) click.send(a,0,ContainerInput.PICKUP);
        }
    }

    private void draw(GuiGraphicsExtractor g) {
        if(!enabled()) return;
        int left=access.uns$leftPos(),top=access.uns$topPos();
        var first=find(pairs.selected());
        if(first!=null) highlight(g,left+first.x,top+first.y,0xffffc34d);
        Slot a=access.uns$hoveredSlot(),b=find(pairs.partner(id(a)));
        if(b==null) return;
        int tint=VisualFeatures.color(7);
        highlight(g,left+a.x,top+a.y,tint);
        highlight(g,left+b.x,top+b.y,tint);
        int dx=b.x-a.x,dy=b.y-a.y;
        int length=(int)Math.round(Math.hypot(dx,dy));
        var pose=g.pose();
        pose.pushMatrix();pose.translate(left+a.x+8,top+a.y+8);pose.rotate((float)Math.atan2(dy,dx));
        g.fill(0,-2,length,2,0x99000000);
        g.fill(0,-1,length,1,tint);
        pose.popMatrix();
    }
    private static void highlight(GuiGraphicsExtractor g,int x,int y,int color) {
        g.fill(x,y,x+16,y+16,(color & 0xffffff)|0x50000000);
        g.fill(x-1,y-1,x+17,y,color);g.fill(x-1,y+16,x+17,y+17,color);
        g.fill(x-1,y,x,y+16,color);g.fill(x+16,y,x+17,y+16,color);
    }
}
