package dev.uns.client;

import java.util.*;
import net.minecraft.client.Minecraft;
import tech.thatgravyboat.skyblockapi.api.location.LocationAPI;
import tech.thatgravyboat.skyblockapi.api.location.SkyBlockAreas;
import tech.thatgravyboat.skyblockapi.api.location.SkyBlockIsland;

final class SlayerLocations {
    record Place(String name,boolean island) {
        String key() { return (island?"island:":"area:")+name.replace('’','\''); }
    }
    private static final Set<String> chosen=new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
    private static final String STORAGE="slayerPlaces";
    private static long lastCheck=Long.MIN_VALUE;
    private static boolean allowed;

    static {
        String saved=UnsClient.STATS.textOption(STORAGE,"");
        if(!saved.isEmpty()) {
            for(String entry:saved.split("\\|")) if(entry.contains(":")) chosen.add(entry);
        } else if(UnsClient.STATS.flag("slayer.locationFilter",false)) {
            // Migrate the former short list without opting existing users into new areas.
            for(String old:Slayers.commonLocations())
                if(UnsClient.STATS.flag("slayer.location."+Slayers.locationKeyForConfig(old),true))
                    chosen.add(new Place(old,false).key());
            for(String extra:UnsClient.STATS.textOption("slayerCustomLocations","").split(","))
                if(!extra.isBlank()) chosen.add(new Place(extra.strip(),false).key());
        }
    }

    static List<Place> catalog(Minecraft client) {
        var areas=new TreeSet<String>(String.CASE_INSENSITIVE_ORDER);
        var registry=SkyBlockAreas.INSTANCE;
        for(var area:registry.getRegisteredAreas$tech_thatgravyboat_skyblock_api().values())
            if(!area.equals(registry.getNONE())) areas.add(area.getName());
        Set<String> islands=new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
        for(SkyBlockIsland island:SkyBlockIsland.values()) islands.add(island.getDisplayName());
        for(String legacy:Slayers.commonLocations()) if(!islands.contains(legacy)) areas.add(legacy);
        areas.addAll(UnsClient.STATS.locations().keySet());
        areas.add(SkyblockContext.area(client));
        for(String extra:UnsClient.STATS.textOption("slayerCustomLocations","").split(",")) areas.add(extra.strip());
        for(String key:chosen) if(key.startsWith("area:")) areas.add(key.substring(5));
        List<Place> result=new ArrayList<>();
        for(String island:islands) result.add(new Place(island,true));
        for(String name:areas) if(!name.isBlank() && !name.contains("|")) result.add(new Place(name,false));
        result.sort(Comparator.comparing(Place::name,String.CASE_INSENSITIVE_ORDER));
        return result;
    }

    static int count() { return chosen.size(); }
    static boolean selected(Place place) { return chosen.contains(place.key()); }
    static void toggle(Place place) {
        if(!chosen.remove(place.key())) chosen.add(place.key());
        save(true);
    }
    static void clear(boolean filter) {
        chosen.clear();
        save(filter);
    }
    private static void save(boolean filter) {
        // Use an explicit empty list so a cleared selection never reloads legacy defaults.
        UnsClient.STATS.setTextOption(STORAGE,chosen.isEmpty()?"-":String.join("|",chosen));
        UnsClient.STATS.setFlag("slayer.locationFilter",filter);
        lastCheck=Long.MIN_VALUE;
    }

    static boolean enabled(Minecraft client) {
        if(!UnsClient.STATS.flag("slayer.locationFilter",false)) return true;
        if(client.level==null || client.player==null || chosen.isEmpty()) return false;
        // Outlines query this for every entity. Resolve the scoreboard only once per tick.
        long tick=client.level.getGameTime();
        if(lastCheck!=tick) {
            lastCheck=tick;
            var api=LocationAPI.INSTANCE;
            var island=api.getIsland();
            String area=SkyblockContext.area(client);
            if(area.isBlank() && api.getArea()!=null) area=api.getArea().getName();
            String islandName=island==null?"":island.getDisplayName();
            if(islandName.isBlank()) {
                for(String line:SkyblockContext.tabLines(client)) {
                    if(!line.strip().startsWith("Area: ")) continue;
                    islandName=line.strip().substring(6).strip();
                    break;
                }
            }
            allowed=selected(new Place(area,false)) || selected(new Place(islandName,true));
        }
        return allowed;
    }

    private SlayerLocations() {}
}
