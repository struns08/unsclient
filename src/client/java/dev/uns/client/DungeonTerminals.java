package dev.uns.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Set;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

/** Local visual terminal hints based on Skyblocker's Dungeon terminal rules (LGPL-3.0-or-later). */
public final class DungeonTerminals {
    private static final Pattern PREFIX = Pattern.compile("What starts with: '([A-Z])'\\?", Pattern.CASE_INSENSITIVE);
    private static final Pattern COLOR = Pattern.compile("Select all the ([A-Z ]+) items!", Pattern.CASE_INSENSITIVE);
    private static final DyeColor[] CYCLE = {DyeColor.RED, DyeColor.ORANGE, DyeColor.YELLOW, DyeColor.GREEN, DyeColor.BLUE};
    private static final Map<Integer, Hint> hints = new HashMap<>();
    private static AbstractContainerScreen<?> activeScreen;
    private static int next;
    private static boolean filter;
    private static AbstractContainerScreen<?> startsScreen;
    private static String startsTitle="";
    private static final Set<Integer> clickedStarts=new HashSet<>();
    private static boolean startsTerminal;
    private record Hint(int color, String clicks) {}

    public static void update(AbstractContainerScreen<?> screen) {
        if (activeScreen != null) hints.clear();
        activeScreen = null;
        next=-1;
        filter=false;
        startsTerminal=false;
        if (!dev.uns.client.dungeon.DungeonManager.active() || !DungeonTools.group(71)
            || !(screen.getMenu() instanceof ChestMenu menu)) return;
        String title = screen.getTitle().getString().replaceAll("§.","").strip();
        if(startsScreen!=screen||!startsTitle.equals(title)) {clickedStarts.clear();startsScreen=screen;startsTitle=title;}
        int slots = menu.getRowCount() * 9;
        if (title.equals("Click in order!")) {
            if(!DungeonTools.on("terminals.solveOrder")) return;
            var remaining = new ArrayList<Slot>();
            for (int i = 0; i < slots; i++) {
                Slot slot = menu.getSlot(i);
                if (slot.getItem().is(Items.STAINED_GLASS_PANE.red())) remaining.add(slot);
            }
            remaining.sort(Comparator.comparingInt(slot -> slot.getItem().getCount()));
            if(!remaining.isEmpty()) next=remaining.getFirst().index;
            for (int i = 0; i < Math.min(3, remaining.size()); i++) {
                hints.put(remaining.get(i).index, new Hint(((224 - i * 64) << 24) | 0x4060ff, ""));
            }
        } else if (title.equals("Change all to same color!")) {
            if(!DungeonTools.on("terminals.solveSameColor")) return;
            cycleHints(menu, slots);
        } else {
            var prefix = PREFIX.matcher(title);
            var color = COLOR.matcher(title);
            boolean lights = title.equals("Correct all the panes!");
            String letter = prefix.matches() ? prefix.group(1).toUpperCase(Locale.ROOT) : "";
            startsTerminal=!letter.isEmpty();
            String dye = color.matches() ? color.group(1).toLowerCase(Locale.ROOT).replace(' ', '_') : "";
            if (!lights && letter.isEmpty() && dye.isEmpty()) return;
            if(!DungeonTools.on("terminals."+(lights?"solvePanes":letter.isEmpty()?"solveColor":"solveStartsWith"))) return;
            if(dye.equals("silver")) dye="light_gray";
            filter=!lights;
            for (int i = 0; i < slots; i++) {
                ItemStack item = menu.getSlot(i).getItem();
                if (item.isEmpty() || letter.isEmpty()&&item.hasFoil()) continue;
                String id = BuiltInRegistries.ITEM.getKey(item.getItem()).getPath();
                boolean matches = lights ? item.is(Items.STAINED_GLASS_PANE.red())
                    : !letter.isEmpty() ? TerminalSelectionRules.startsWith(item.getHoverName().getString(),letter,item.hasFoil(),
                        item.is(Items.WRITTEN_BOOK)||item.is(Items.ENCHANTED_BOOK)||item.is(Items.ENCHANTED_GOLDEN_APPLE),clickedStarts.contains(i))
                    : matchesDye(id, dye);
                if (matches) hints.put(i, new Hint(lights?0x88ff4444:0x8855ff66, ""));
            }
        }
        activeScreen = screen;
    }

    private static boolean matchesDye(String id, String dye) {
        return id.equals(dye + "_dye") || id.equals(dye + "_wool") || id.equals(dye + "_terracotta")
            || id.equals(dye + "_stained_glass") || (dye.equals("white") && id.equals("bone_meal"))
            || (dye.equals("black") && id.equals("ink_sac")) || (dye.equals("brown") && id.equals("cocoa_beans"))
            || (dye.equals("blue") && id.equals("lapis_lazuli"));
    }

    private static void cycleHints(ChestMenu menu, int slots) {
        int[] counts = new int[CYCLE.length];
        var colors = new HashMap<Integer, Integer>();
        for (int slot = 0; slot < slots; slot++) {
            ItemStack item = menu.getSlot(slot).getItem();
            for (int color = 0; color < CYCLE.length; color++) {
                if (item.is(Items.STAINED_GLASS_PANE.pick(CYCLE[color]))) {
                    counts[color]++;
                    colors.put(slot, color);
                    break;
                }
            }
        }
        int target=0, best=Integer.MAX_VALUE;
        for (int candidate=0;candidate<counts.length;candidate++) {
            int cost=0;
            for (int i=0;i<counts.length;i++) cost+=counts[i]*Math.abs(clicks(i,candidate));
            if(cost<best) {best=cost;target=candidate;}
        }
        for (var slot : colors.entrySet()) {
            int clicks = clicks(slot.getValue(), target);
            if (clicks != 0) {
                hints.put(slot.getKey(), new Hint(0x7755aaff, (clicks > 0 ? "+" : "") + clicks));
            }
        }
    }

    private static int clicks(int color, int target) {
        int forward = Math.floorMod(target - color, CYCLE.length);
        return forward <= CYCLE.length / 2 ? forward : forward - CYCLE.length;
    }

    public static void draw(GuiGraphicsExtractor graphics, AbstractContainerScreen<?> screen, Slot slot) {
        if (screen != activeScreen) return;
        Hint hint = hints.get(slot.index);
        if (hint == null) return;
        graphics.fill(slot.x, slot.y, slot.x + 16, slot.y + 16, hint.color());
        if (!hint.clicks().isEmpty()) {
            graphics.text(Minecraft.getInstance().font, hint.clicks(), slot.x + 1, slot.y + 1, 0xffffcc55, true);
        }
    }

    private static boolean handles(AbstractContainerScreen<?> screen,Slot slot) {
        return slot!=null && screen==activeScreen && slot.index>=0
            && screen.getMenu() instanceof ChestMenu m && slot.index<m.getRowCount()*9 && slot==m.getSlot(slot.index);
    }
    public static boolean hide(AbstractContainerScreen<?> screen,Slot slot) {
        return filter && handles(screen,slot) && DungeonTools.on("terminals.hideWrong") && !hints.containsKey(slot.index);
    }
    public static boolean block(AbstractContainerScreen<?> screen,Slot slot,int button) {
        if(!handles(screen,slot)) return false;
        update(screen);
        if(!handles(screen,slot)) return false;
        var hint=hints.get(slot.index);
        // Written books already glow before selection; remember actual clicks instead
        // of confusing their native glint with a server completion marker.
        if(startsTerminal && hint!=null && (button==0||button==1))clickedStarts.add(slot.index);
        if(!DungeonTools.on("terminals.blockIncorrectClicks"))return false;
        if(hint==null || next>=0 && slot.index!=next) return true;
        return !hint.clicks.isEmpty() && button!=(hint.clicks.startsWith("-")?1:0);
    }
    private DungeonTerminals() {}
}
