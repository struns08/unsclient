package dev.uns.client;

import java.util.*;

final class EquipmentPresetRules {
    static String normalize(String text) {return text==null?"":text.replaceAll("§.","").strip().toUpperCase(Locale.ROOT).replace(' ','_');}
    static Set<String> ids(String text) {
        Set<String> ids=new LinkedHashSet<>();for(String id:text.split(",")) {String clean=normalize(id);if(!clean.isEmpty()) ids.add(clean);}return ids;
    }
    static List<String> missing(String expected,Set<String> worn) {
        return ids(expected).stream().filter(id->!worn.contains(id)).toList();
    }
    static String activity(String island,String tool) {
        if(island==null) return "";
        if(island.equals("THE_CATACOMBS")) return "Dungeons";
        if(tool.equals("Fishing")) return "Fishing";
        if(List.of("GALATEA","THE_PARK","TORRHUS_CANYON").contains(island)) return "Foraging";
        if(List.of("DWARVEN_MINES","CRYSTAL_HOLLOWS","MINESHAFT","GOLD_MINES","DEEP_CAVERNS").contains(island)) return "Mining";
        if(island.equals("GARDEN") || island.equals("THE_BARN")) return "Farming";
        if(island.equals("BACKWATER_BAYOU") || island.equals("LOTUS_ATOLL")) return "Fishing";
        if(island.equals("HUB") || island.equals("PRIVATE_ISLAND")) return tool;
        if(island.equals("THE_END") || island.equals("CRIMSON_ISLE") || island.equals("SPIDERS_DEN")) return "Combat";
        return "";
    }
    private EquipmentPresetRules() {}
}
