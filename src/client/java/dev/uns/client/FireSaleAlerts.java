package dev.uns.client;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.client.Minecraft;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** Notifies when a new Fire Sale item appears in the SkyBlock player list. */
final class FireSaleAlerts {
    private static final Pattern ITEM=Pattern.compile("^(.*): (\\d*)/([0-9.]*)k$");
    private static Set<String> previous=Set.of();
    private static boolean initialized;

    private FireSaleAlerts() {}

    static void tick(Minecraft client) {
        if(client.player==null || !SkyblockContext.onSkyblock(client)) {
            previous=Set.of();
            initialized=false;
            return;
        }

        Map<String,String> current=new HashMap<>();
        for(String line:SkyblockContext.tabLines(client)) {
            Matcher match=ITEM.matcher(line.strip());
            if(match.matches()) current.put(match.group(1).strip(),match.group(2));
        }
        Set<String> names=new HashSet<>(current.keySet());
        if(initialized && UnsClient.STATS.flag("fireSaleAlerts",false)) {
            for(String item:names) {
                if(!previous.contains(item))
                    NotificationHud.show("FIRE SALE",item+" is available",
                        new ItemStack(Items.GOLD_INGOT),
                        (UnsClient.STATS.option("fireSaleCardDuration",1,3)+2)*1000);
            }
        }
        previous=Set.copyOf(names);
        initialized=true;
    }
}
