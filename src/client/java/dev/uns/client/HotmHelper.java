package dev.uns.client;

import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/** HOTM perk level labels and powder progress/cost tooltip details. */
public final class HotmHelper {
    private enum Powder { MITHRIL, GEMSTONE, GLACITE }
    private record Perk(String name,double exponent,int maxLevel,Powder powder,boolean offsetCost) {}
    private static final Perk[] PERKS={
        p("Mining Speed",3,50,Powder.MITHRIL),p("Mining Fortune",3.05,50,Powder.MITHRIL),
        p("Titanium Insanium",3.1,50,Powder.MITHRIL),p("Luck of the Cave",3.07,45,Powder.MITHRIL),
        p("Efficient Miner",2.6,100,Powder.MITHRIL),p("Quick Forge",3.2,20,Powder.MITHRIL),
        p("Old School",4,20,Powder.GEMSTONE),p("Professional",2.3,140,Powder.GEMSTONE),
        p("Mole",2.17883,200,Powder.GEMSTONE),p("Gem Lover",4,20,Powder.GEMSTONE),
        p("Seasoned Mineman",2.3,100,Powder.GEMSTONE),p("Fortunate Mineman",3.2,50,Powder.GEMSTONE),
        p("Blockhead",4,20,Powder.GEMSTONE),p("Keep It Cool",3.07,50,Powder.GEMSTONE),
        p("Lonesome Miner",3.07,45,Powder.GEMSTONE),p("Great Explorer",4,20,Powder.GEMSTONE),
        p("Powder Buff",3.2,50,Powder.GEMSTONE),p("Speedy Mineman",3.2,50,Powder.GEMSTONE),
        p("Subterranean Fisher",3.07,40,Powder.GEMSTONE),
        p("No Stone Unturned",3.05,50,Powder.GLACITE),p("Strong Arm",2.3,100,Powder.GLACITE),
        p("Steady Hand",2.6,100,Powder.GLACITE),p("Warm Heart",3.1,50,Powder.GLACITE),
        p("Surveyor",4,20,Powder.GLACITE),p("Metal Head",4,20,Powder.GLACITE),
        p("Rags to Riches",3.05,50,Powder.GLACITE),p("Eager Adventurer",2.3,100,Powder.GLACITE),
        p("Crystalline",3.3,50,Powder.GLACITE),p("Gifts from the Departed",2.45,100,Powder.GLACITE),
        new Perk("Mining Master",5,10,Powder.GLACITE,true),
        p("Dead Man's Chest",3.2,50,Powder.GLACITE),p("Vanguard Seeker",3.1,50,Powder.GLACITE)
    };
    private static final Pattern LEVEL=Pattern.compile("(?i)(?:\\blevel\\s*)?(\\d+)\\s*/\\s*(\\d+)");
    private static final NumberFormat FORMAT=NumberFormat.getIntegerInstance(Locale.US);

    private HotmHelper() {}
    private static Perk p(String name,double exponent,int max,Powder powder) {return new Perk(name,exponent,max,powder,false);}

    public static void drawSlot(GuiGraphicsExtractor g,AbstractContainerScreen<?> screen,Slot slot) {
        if(!enabled() || !inHotm(screen) || !slot.hasItem() || !UnsClient.STATS.flag("hotmStack",true)) return;
        Level level=readLevel(slot.getItem());
        if(level==null) return;
        var client=Minecraft.getInstance();
        String text=Integer.toString(level.current);
        g.text(client.font,text,slot.x+16-client.font.width(text),slot.y+8,0xffffffff,true);
    }

    static void tooltip(ItemStack item,List<Component> lines) {
        var client=Minecraft.getInstance();
        if(!enabled() || !inHotm(client.gui.screen()) || lines.isEmpty()) return;
        Perk perk=find(item.getHoverName().getString());
        if(perk==null) return;
        Level level=readLevel(item);
        if(level==null) return;
        int max=Math.min(perk.maxLevel,level.max>0?level.max:perk.maxLevel);
        int current=Math.clamp(level.current,0,max);

        List<Component> details=new ArrayList<>();
        if(UnsClient.STATS.flag("hotmProgress",true)) {
            long spent=costTo(perk,current),total=costTo(perk,max);
            long percent=total<=0?100:Math.round(spent*100.0/total);
            String powder=powderName(perk.powder);
            details.add(Component.literal("Powder ").withStyle(ChatFormatting.GRAY)
                .append(Component.literal(FORMAT.format(spent)).withStyle(ChatFormatting.WHITE))
                .append(Component.literal(" / "+FORMAT.format(total)+" "+powder+" ("+percent+"%)").withStyle(ChatFormatting.GRAY)));
        }
        if(current<max && UnsClient.STATS.flag("hotmShiftCost",true)) {
            int target=Math.min(max,current+10);
            addCost(details,"Cost ("+(target-current)+" levels)",costBetween(perk,current,target),perk.powder);
        }
        if(current<max && UnsClient.STATS.flag("hotmTotalLeft",true)) {
            addCost(details,"Cost to max ("+(max-current)+" levels)",costBetween(perk,current,max),perk.powder);
        }
        if(details.isEmpty()) return;
        details.add(CommonComponents.EMPTY);
        int insert=lines.size();
        for(int i=0;i<lines.size();i++) {
            if(lines.get(i).getString().replaceAll("§.","").strip().toLowerCase(Locale.ROOT).startsWith("level")) {
                insert=i+1;
                break;
            }
        }
        lines.addAll(insert,details);
    }

    private static void addCost(List<Component> lines,String label,long amount,Powder powder) {
        lines.add(Component.literal(label+": ").withStyle(ChatFormatting.GRAY)
            .append(Component.literal(FORMAT.format(amount)).withStyle(ChatFormatting.YELLOW))
            .append(Component.literal(" "+powderName(powder)).withStyle(powderColor(powder))));
    }

    private static long costBetween(Perk perk,int current,int target) {
        return Math.max(0,costTo(perk,target)-costTo(perk,current));
    }

    private static long costTo(Perk perk,int level) {
        long total=0;
        // First HOTM level is free. The next level's cost is based on its target level.
        for(int target=2;target<=level;target++) {
            double base=target+(perk.offsetCost?6:0);
            total+=Math.max(0,(long)Math.pow(base,perk.exponent));
        }
        return total;
    }

    private static String powderName(Powder powder) {
        return switch(powder) {
            case MITHRIL -> "Mithril Powder";
            case GEMSTONE -> "Gemstone Powder";
            case GLACITE -> "Glacite Powder";
        };
    }

    private static ChatFormatting powderColor(Powder powder) {
        return switch(powder) {
            case MITHRIL -> ChatFormatting.GREEN;
            case GEMSTONE -> ChatFormatting.LIGHT_PURPLE;
            case GLACITE -> ChatFormatting.AQUA;
        };
    }

    private static Perk find(String name) {
        String normalized=normalize(name);
        for(Perk perk:PERKS) if(normalized.equals(normalize(perk.name))) return perk;
        return null;
    }

    private static String normalize(String value) {
        return value.replaceAll("§.","").toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]","");
    }

    private static Level readLevel(ItemStack item) {
        var lore=item.get(net.minecraft.core.component.DataComponents.LORE);
        if(lore==null) return null;
        for(Component line:lore.lines()) {
            Matcher matcher=LEVEL.matcher(line.getString().replaceAll("§.",""));
            if(matcher.find()) {
                try {return new Level(Integer.parseInt(matcher.group(1)),Integer.parseInt(matcher.group(2)));}
                catch(NumberFormatException ignored) {return null;}
            }
        }
        return null;
    }

    private static boolean enabled() {return UnsClient.STATS.flag("hotmHelper",false);}

    private static boolean inHotm(Object screen) {
        if(!(screen instanceof AbstractContainerScreen<?> container)) return false;
        String title=container.getTitle().getString().replaceAll("§.","").strip();
        return title.equalsIgnoreCase("Heart of the Mountain");
    }

    private record Level(int current,int max) {}
}
