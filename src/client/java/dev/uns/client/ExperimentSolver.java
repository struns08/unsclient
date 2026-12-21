package dev.uns.client;

import java.util.*;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** State transitions follow Skyblocker's experiment solvers (LGPL-3.0). */
public final class ExperimentSolver {
    private enum State { REMEMBER, WAIT, SHOW, END }
    private static AbstractContainerMenu board;
    private static String game="";
    private static State state=State.REMEMBER;
    private static final List<String> sequence=new ArrayList<>();
    private static final Map<Integer,ItemStack> memory=new HashMap<>();
    private static int shown,activeSlot,next,clicked=-1;
    private static boolean single;
    private static ItemStack current=ItemStack.EMPTY;
    private static final Set<Integer> duplicates=new HashSet<>();
    private static void reset() {
        board=null;game="";state=State.REMEMBER;sequence.clear();memory.clear();duplicates.clear();
        shown=activeSlot=next=0;clicked=-1;current=ItemStack.EMPTY;
    }
    private static String color(ItemStack stack) {
        return BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath()
            .replace("_stained_glass_pane","").replace("_stained_glass","").replace("_terracotta","");
    }
    public static void update(AbstractContainerScreen<?> screen) {
        String title=screen.getTitle().getString();
        String type=title.startsWith("Chronomatron (")?"chrono":title.startsWith("Ultrasequencer (")?"ultra":
            title.startsWith("Superpairs (")?"pairs":"";
        if(type.isEmpty() || !UnsClient.STATS.flag("experiments",false)
            || !SkyblockContext.onSkyblock(net.minecraft.client.Minecraft.getInstance())
            || screen.getMenu().slots.size()<50) {reset();return;}
        if(board!=screen.getMenu()) {
            reset();board=screen.getMenu();game=type;
            single=title.endsWith("(High)") || title.endsWith("(Grand)") || title.endsWith("(Supreme)");
            if(game.equals("pairs")) state=State.SHOW;
        }
        if(game.equals("ultra") && state==State.REMEMBER
            && board.getSlot(49).getItem().getHoverName().getString().equals("Remember the pattern!")) {
            for(int i=9;i<45;i++) rememberNumber(i,board.getSlot(i).getItem());
        }
        if(game.equals("pairs") && clicked>=0 && !memory.containsKey(clicked)) rememberPair(clicked,board.getSlot(clicked).getItem());
    }
    private static void rememberNumber(int slot,ItemStack stack) {
        if(!stack.isEmpty() && stack.getHoverName().getString().matches("\\d+")) memory.put(slot,stack.copy());
    }
    private static void rememberPair(int slot,ItemStack stack) {
        if(stack.isEmpty() || stack.is(Items.STAINED_GLASS.cyan()) || stack.is(Items.STAINED_GLASS_PANE.black())) return;
        for(var e:memory.entrySet()) if(e.getKey()!=slot && ItemStack.matches(e.getValue(),stack)) {
            duplicates.add(slot);duplicates.add(e.getKey());
        }
        memory.put(slot,stack.copy());current=stack.copy();
    }
    /** Called for each server slot update so short flashes cannot be missed between frames. */
    public static void slotChanged(AbstractContainerMenu menu,int slot,ItemStack stack) {
        if(menu!=board || slot<0 || slot>=54) return;
        if(game.equals("pairs")) {
            if(slot==clicked && !memory.containsKey(slot)) rememberPair(slot,stack);
            return;
        }
        if(slot==49) {
            String timer=stack.getHoverName().getString();
            if(timer.startsWith("Timer: ")) {
                if(state==State.REMEMBER || state==State.WAIT) {state=State.SHOW;next=0;}
            } else if(timer.equals("Remember the pattern!") && (state==State.END || state==State.SHOW)) {
                state=State.REMEMBER;shown=activeSlot=next=0;
                if(game.equals("ultra")) memory.clear();
            }
            return;
        }
        if(game.equals("chrono") && state==State.REMEMBER && slot>=17 && slot<=(single?25:34)) {
            if(activeSlot==0 && stack.hasFoil()) {
                if(shown>=sequence.size()) {sequence.add(color(stack));state=State.WAIT;}
                else shown++;
                activeSlot=slot;
            } else if(activeSlot==slot && !stack.hasFoil()) activeSlot=0;
        } else if(game.equals("ultra") && state==State.REMEMBER && slot>=9 && slot<45) rememberNumber(slot,stack);
    }
    private static int ultraSlot(int number) {
        for(var e:memory.entrySet()) if(e.getValue().getCount()==number) return e.getKey();
        return -1;
    }
    private static boolean correct(Slot slot) {
        if(game.equals("chrono")) return next<sequence.size() && color(slot.getItem()).equals(sequence.get(next));
        return game.equals("ultra") && slot.index==ultraSlot(next+1);
    }
    public static boolean block(Slot slot) {
        if(slot==null || board==null || state!=State.SHOW || !UnsClient.STATS.flag("blockWrong",true)
            || slot.index<9 || slot.index>=45 || game.equals("pairs")) return false;
        return !correct(slot);
    }
    public static void click(Slot slot) {
        if(slot==null || board==null || state!=State.SHOW || slot.index<9 || slot.index>=45) return;
        if(game.equals("pairs")) {clicked=slot.index;current=ItemStack.EMPTY;}
        else if(correct(slot)) {
            next++;
            if(game.equals("chrono") && next>=sequence.size() || game.equals("ultra") && ultraSlot(next+1)<0) state=State.END;
        }
    }
    public static void draw(GuiGraphicsExtractor g,Slot slot) {
        if(board==null || state!=State.SHOW || slot.index<9 || slot.index>=45) return;
        int i=slot.index,accent=0;
        ItemStack saved=memory.get(i);
        if(!game.equals("pairs") && correct(slot)) accent=0xff55ff55;
        if(game.equals("pairs") && saved!=null && !ItemStack.matches(saved,slot.getItem())) {
            if(!current.isEmpty() && ItemStack.matches(saved,current)
                && slot.getItem().getHoverName().getString().equals("Click a second button!")) accent=0xff55ff55;
            else accent=duplicates.contains(i)?0xffffff55:0xffff5555;
        }
        if(saved!=null && !game.equals("chrono") && !ItemStack.matches(saved,slot.getItem())) {
            g.item(saved,slot.x,slot.y);
            if(game.equals("ultra")) g.itemDecorations(net.minecraft.client.Minecraft.getInstance().font,saved,slot.x,slot.y,null);
        }
        if(accent!=0) g.fill(slot.x,slot.y,slot.x+16,slot.y+16,0x66000000 | (accent & 0xffffff));
    }
    private ExperimentSolver() {}
}
