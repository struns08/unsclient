package dev.uns.client;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.client.Minecraft;
import net.minecraft.core.component.DataComponents;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.world.item.ItemStack;

/** Watches the held drill's lore and emits cards when configured fuel thresholds are crossed. */
public final class DrillFuelAlerts {
    private static final int[] THRESHOLDS={0,5,10,25,50,75};
    private static final long SWITCH_COOLDOWN_NS=15_000_000_000L;
    private static long nextSwitchWarning;
    private static final Pattern FUEL=Pattern.compile(
        "(?i)^Fuel:\\s*([0-9][0-9,]*(?:\\.\\d+)?)([km]?)\\s*/\\s*([0-9][0-9,]*(?:\\.\\d+)?)([km]?)$");
    private static String trackedItem="";
    private static long previousFuel=-1,previousCapacity=-1;

    private record Reading(long current,long capacity) {}

    private DrillFuelAlerts() {}

    static void tick(Minecraft client) {
        if(!UnsClient.STATS.flag("fuelNotifications",false) || client.player==null
            || !SkyblockContext.onSkyblock(client)) {
            if(client.player==null) nextSwitchWarning=0;
            reset();
            return;
        }
        ItemStack stack=client.player.getMainHandItem();
        Reading reading=readFuel(stack);
        if(reading==null) {
            reset();
            return;
        }

        String identity=client.player.getInventory().getSelectedSlot()+"|"
            +stack.getHoverName().getString()+"|"+reading.capacity();
        if(!identity.equals(trackedItem) || reading.capacity()!=previousCapacity || previousFuel<0) {
            trackedItem=identity;
            previousCapacity=reading.capacity();
            previousFuel=reading.current();
            warnIfAlreadyLow(stack,reading);
            return;
        }

        if(reading.current()<previousFuel) {
            for(int threshold:THRESHOLDS) {
                if(!enabled(threshold)) continue;
                if(previousFuel*100L>reading.capacity()*threshold
                    && reading.current()*100L<=reading.capacity()*threshold) {
                    show(stack,threshold,false,reading);
                    break;
                }
            }
        }
        previousFuel=reading.current();
    }

    private static void warnIfAlreadyLow(ItemStack stack,Reading reading) {
        if(nextSwitchWarning!=0 && System.nanoTime()<nextSwitchWarning) return;
        for(int threshold:THRESHOLDS) {
            if(enabled(threshold) && reading.current()*100L<=reading.capacity()*threshold) {
                show(stack,threshold,true,reading);
                return;
            }
        }
    }

    private static void show(ItemStack stack,int threshold,boolean alreadyLow,Reading reading) {
        nextSwitchWarning=System.nanoTime()+SWITCH_COOLDOWN_NS;
        String detail=alreadyLow
            ? (reading.current()*100L/reading.capacity())+"% fuel remaining"
            : "Fuel reached "+threshold+"%.";
        NotificationHud.showFuel("DRILL FUEL",detail,stack,3000);
        if(UnsClient.STATS.flag("drillFuelSound",true)) AlertSound.play("drillFuelSoundVolume");
    }

    private static boolean enabled(int threshold) {
        return UnsClient.STATS.flag("fuelWarning"+threshold,true);
    }

    /** Null keeps vanilla durability/count rendering, empty text hides the number. */
    public static String itemDecoration(ItemStack stack) {
        if(!UnsClient.STATS.flag("hotmHelper",false)||inSackMenu()) return null;
        int mode=UnsClient.STATS.option("drillFuelItemDisplay",0,3);
        if(mode==0) return null;
        Reading reading=readFuel(stack);
        if(reading==null) return null;
        return mode==1?Math.round(reading.current()*100f/reading.capacity())+"%":"";
    }

    public static boolean hideDurabilityBar(ItemStack stack) {
        return UnsClient.STATS.flag("hotmHelper",false)
            && !inSackMenu()&&UnsClient.STATS.option("drillFuelItemDisplay",0,3)!=0&&readFuel(stack)!=null;
    }

    private static boolean inSackMenu() {
        Screen screen=Minecraft.getInstance().gui.screen();
        return screen!=null&&screen.getTitle().getString().toLowerCase(Locale.ROOT).contains("sack");
    }

    private static Reading readFuel(ItemStack stack) {
        var lore=stack.get(DataComponents.LORE);
        if(lore==null) return null;
        for(var line:lore.lines()) {
            Matcher matcher=FUEL.matcher(line.getString().replaceAll("§.","").strip());
            if(!matcher.matches()) continue;
            try {
                long current=amount(matcher.group(1),matcher.group(2));
                long capacity=amount(matcher.group(3),matcher.group(4));
                if(capacity<=0) return null;
                return new Reading(Math.min(current,capacity),capacity);
            } catch(ArithmeticException | NumberFormatException ignored) {
                return null;
            }
        }
        return null;
    }

    private static long amount(String digits,String suffix) {
        int factor=switch(suffix.toLowerCase(Locale.ROOT)) {
            case "k" -> 1_000;
            case "m" -> 1_000_000;
            default -> 1;
        };
        return new java.math.BigDecimal(digits.replace(",","")).multiply(java.math.BigDecimal.valueOf(factor)).intValueExact();
    }

    private static void reset() {
        trackedItem="";
        previousFuel=-1;
        previousCapacity=-1;
    }
}
