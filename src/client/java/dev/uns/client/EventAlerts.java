package dev.uns.client;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import dev.uns.client.mixin.BossHealthOverlayAccessor;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicBoolean;
import net.minecraft.client.Minecraft;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.slf4j.LoggerFactory;

/** Fetches the public event calendar and emits one configured reminder per scheduled event. */
final class EventAlerts {
    private static final URI CALENDAR=URI.create("https://hysky.de/api/calendar");
    private static final HttpClient HTTP=HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(8)).build();
    private static final AtomicBoolean REFRESHING=new AtomicBoolean();
    private static final org.slf4j.Logger LOGGER=LoggerFactory.getLogger("Uns");
    private static volatile List<ScheduledEvent> events=List.of();
    private static volatile long nextRefresh;
    private static long previousSecond=System.currentTimeMillis()/1000;
    private static final DonExpressoTimer DON_EXPRESSO=new DonExpressoTimer();
    private static long nextBossScan;

    private record ScheduledEvent(long start,int duration,String name) {}
    private record Reminder(String setting,int minutes) {}
    private static final Reminder[] REMINDERS={
        new Reminder("eventReminderAtStart",0),
        new Reminder("eventReminder1Min",1),
        new Reminder("eventReminder5Min",5),
        new Reminder("eventReminder10Min",10)
    };

    private EventAlerts() {}

    static List<String> choices() {
        var names=new java.util.TreeSet<String>(String.CASE_INSENSITIVE_ORDER);
        names.addAll(List.of("Dark Auction","Fishing Festival","Bonus Fishing Festival","Mining Fiesta","Bonus Mining Fiesta",
            "Jacob's Farming Contest","New Year Celebration","Election Over!","Election Booth Opens","Mayor Jerry",
            "Spooky Festival","Season of Jerry","Jerry's Workshop Opens","Cult of the Fallen Star","Traveling Zoo","Don Expresso"));
        for(var event:events) names.add(event.name());
        return List.copyOf(names);
    }
    static String selectionKey(String name) {
        return "eventSelected."+name.toLowerCase(Locale.ROOT).replace('’','\'').replaceAll("[^a-z0-9]+","_").replaceAll("_$","");
    }
    static boolean selected(String name) {return UnsClient.STATS.flag(selectionKey(name),UnsClient.STATS.flag("eventSelectionDefault",true));}
    static void selectAll(boolean enabled) {
        UnsClient.STATS.setFlag("eventSelectionDefault",enabled);
        for(String name:choices()) UnsClient.STATS.setFlag(selectionKey(name),enabled);
        UnsClient.STATS.save();
    }

    static void tick(Minecraft client) {
        long now=System.currentTimeMillis()/1000;
        if(client.player==null || !SkyblockContext.onSkyblock(client)
            || !UnsClient.STATS.flag("eventAlerts",false)) {
            previousSecond=now;
            return;
        }
        tickDonExpresso(client);
        refreshIfNeeded(now);
        int cardDuration=(UnsClient.STATS.option("eventCardDuration",1,3)+2)*1000;
        for(ScheduledEvent event:events) {
            if(!selected(event.name())) continue;
            if(event.start()+event.duration()<now) continue;
            for(Reminder reminder:REMINDERS) {
                if(!UnsClient.STATS.flag(reminder.setting(),reminder.minutes()==5)) continue;
                long trigger=event.start()-reminder.minutes()*60L;
                if(previousSecond<trigger && now>=trigger && event.start()>=now) {
                    NotificationHud.show("EVENT STARTING",event.name()+" starts in "+timeUntil(event.start()-now),
                        new ItemStack(iconFor(event.name())),cardDuration);
                }
            }
        }
        previousSecond=now;
    }

    private static void tickDonExpresso(Minecraft client) {
        long now=System.nanoTime();
        if(nextBossScan!=0 && now<nextBossScan) return;
        nextBossScan=now+100_000_000L;
        var overlay=(BossHealthOverlayAccessor)client.gui.hud.getBossOverlay();
        for(var bar:overlay.uns$events().values()) {
            int seconds=DonExpressoTimer.seconds(bar.getName().getString());
            if(seconds<0) continue;
            var warning=DON_EXPRESSO.observe(seconds,now/1_000_000_000L);
            if(warning!=null && selected("Don Expresso") && UnsClient.STATS.flag(warning.setting(),true)) {
                NotificationHud.show("DON EXPRESSO LEAVING","Don Expresso leaves in "+warning.label(),
                    new ItemStack(Items.CLOCK),(UnsClient.STATS.option("eventCardDuration",1,3)+2)*1000);
                if(UnsClient.STATS.flag("donExpressoSound",true)) AlertSound.play("donExpressoSoundVolume");
            }
            return;
        }
    }

    private static void refreshIfNeeded(long now) {
        long nowMillis=now*1000;
        if(nowMillis<nextRefresh || !REFRESHING.compareAndSet(false,true)) return;
        nextRefresh=nowMillis+60_000;
        try {
            HttpRequest request=HttpRequest.newBuilder(CALENDAR).timeout(Duration.ofSeconds(15))
                .header("User-Agent","Uns-Minecraft-Mod").GET().build();
            HTTP.sendAsync(request,HttpResponse.BodyHandlers.ofString())
                .thenApply(EventAlerts::parseEvents)
                .whenComplete((loaded,error)->{
                    REFRESHING.set(false);
                    if(error!=null) {
                        nextRefresh=System.currentTimeMillis()+60_000;
                        LOGGER.warn("Could not load the SkyBlock event calendar",error);
                    } else {
                        events=loaded;
                        nextRefresh=System.currentTimeMillis()+30*60_000;
                    }
                });
        } catch(RuntimeException error) {
            REFRESHING.set(false);
            nextRefresh=System.currentTimeMillis()+60_000;
            LOGGER.warn("Could not request the SkyBlock event calendar",error);
        }
    }

    private static List<ScheduledEvent> parseEvents(HttpResponse<String> response) {
        if(response.statusCode()!=200)
            throw new IllegalStateException("Event calendar returned HTTP "+response.statusCode());
        List<ScheduledEvent> parsed=new ArrayList<>();
        for(JsonElement element:JsonParser.parseString(response.body()).getAsJsonArray()) {
            var event=element.getAsJsonObject();
            parsed.add(new ScheduledEvent(event.get("timestamp").getAsLong(),
                event.get("duration").getAsInt(),event.get("event").getAsString()));
        }
        return List.copyOf(parsed);
    }

    private static String timeUntil(long seconds) {
        if(seconds<=0) return "now";
        if(seconds>=60) return ((seconds+59)/60)+" min";
        return seconds+" sec";
    }

    private static net.minecraft.world.item.Item iconFor(String event) {
        String name=event.toLowerCase(Locale.ROOT);
        if(name.contains("fishing")) return Items.FISHING_ROD;
        if(name.contains("mining")) return Items.IRON_PICKAXE;
        if(name.contains("jacob") || name.contains("farming")) return Items.IRON_HOE;
        if(name.contains("new year")) return Items.CAKE;
        if(name.contains("election")) return Items.JUKEBOX;
        if(name.contains("jerry")) return Items.SNOWBALL;
        if(name.contains("spooky")) return Items.JACK_O_LANTERN;
        if(name.contains("zoo")) return Items.HAY_BLOCK;
        if(name.contains("dark auction")) return Items.NETHER_BRICK;
        return Items.CLOCK;
    }
}
