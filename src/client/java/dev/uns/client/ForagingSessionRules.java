package dev.uns.client;

import java.util.*;

/** Canonical material balance, independent of where a drop is stored. */
final class ForagingSessionRules {
    static final List<String> WOODS=List.of("OAK_LOG","SPRUCE_LOG","BIRCH_LOG","JUNGLE_LOG","ACACIA_LOG","DARK_OAK_LOG","FIG_LOG","MANGROVE_LOG","HELIX_LOG");
    static final List<String> ITEMS=WOODS.stream().flatMap(id->java.util.stream.Stream.of(id,"ENCHANTED_"+id)).toList();
    static String canonical(String id) {
        if(id==null) return "";
        String key=id.toUpperCase(Locale.ROOT).replace("MINECRAFT:","").replace('-',':');
        boolean enchanted=key.startsWith("ENCHANTED_");
        if(enchanted) key=key.substring(10);
        key=switch(key) {case "LOG","LOG:0"->"OAK_LOG";case "LOG:1"->"SPRUCE_LOG";case "LOG:2"->"BIRCH_LOG";case "LOG:3"->"JUNGLE_LOG";case "LOG_2","LOG_2:0"->"ACACIA_LOG";case "LOG_2:1"->"DARK_OAK_LOG";default->key;};
        return WOODS.contains(key)?(enchanted?"ENCHANTED_":"")+key:"";
    }
    static Map<String,Long> combined(Map<String,? extends Number> inventory,Map<String,? extends Number> sacks) {
        Map<String,Long> totals=new HashMap<>();
        for(var source:List.of(inventory,sacks)) source.forEach((id,count)->{
            String key=canonical(id);
            if(!key.isEmpty() && count!=null && count.longValue()>0) totals.merge(key,count.longValue(),Long::sum);
        });
        return totals;
    }
    static ProfitLedger.Packing packing(String id) {
        return id.startsWith("ENCHANTED_") && WOODS.contains(id.substring(10))
            ?new ProfitLedger.Packing(id.substring(10),160,1):null;
    }
    static Map<String,Long> changes(Map<String,Long> before,Map<String,Long> after) {
        Set<String> ids=new HashSet<>(before.keySet());ids.addAll(after.keySet());
        Map<String,Long> delta=new HashMap<>();for(String id:ids) {
            long difference=after.getOrDefault(id,0L)-before.getOrDefault(id,0L);
            if(difference!=0) delta.put(id,difference);
        }return delta;
    }
    static String legacyId(String id) {
        if(id.startsWith("ENCHANTED_")) return id;
        return switch(id) {case "OAK_LOG"->"LOG";case "SPRUCE_LOG"->"LOG:1";case "BIRCH_LOG"->"LOG:2";case "JUNGLE_LOG"->"LOG:3";case "ACACIA_LOG"->"LOG_2";case "DARK_OAK_LOG"->"LOG_2:1";default->id;};
    }
    private ForagingSessionRules() {}
}
