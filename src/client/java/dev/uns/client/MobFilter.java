package dev.uns.client;

import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/** Names are SkyBlock labels, types are exact Minecraft registry IDs. */
final class MobFilter {
    private static final Pattern FORMAT=Pattern.compile("§.|[\u200B-\u200F\uFEFF]");
    private static final Pattern LEVEL=Pattern.compile("^.*?\\[Lv\\s*\\d+\\]\\s*",Pattern.CASE_INSENSITIVE);
    private static final Pattern HEALTH=Pattern.compile("\\s+(?:[\\d,.]+[kmbt]?/)?[\\d,.]+[kmbt]?\\s*[❤♥\uE010].*$",Pattern.CASE_INSENSITIVE);
    private final Set<String> names=new HashSet<>(),types=new HashSet<>();
    private String lastNames="",lastTypes="";
    private boolean exact;

    void update(String nameList,String typeList,boolean exact) {
        this.exact=exact;
        if(!nameList.equals(lastNames)) {
            lastNames=nameList;
            names.clear();
            for(String value:nameList.split(",")) {
                String name=cleanName(value);
                if(!name.isEmpty()) names.add(name);
            }
        }
        if(!typeList.equals(lastTypes)) {
            lastTypes=typeList;
            types.clear();
            for(String value:typeList.split(",")) {
                String id=value.strip().toLowerCase(Locale.ROOT).replace(' ','_');
                if(!id.isEmpty()) types.add(id.contains(":")?id:"minecraft:"+id);
            }
        }
    }

    static String cleanName(String raw) {
        String name=FORMAT.matcher(raw).replaceAll("").strip();
        name=LEVEL.matcher(name).replaceFirst("");
        return HEALTH.matcher(name).replaceFirst("").strip().toLowerCase(Locale.ROOT);
    }

    boolean hasNames() {return !names.isEmpty();}
    boolean hasTypes() {return !types.isEmpty();}
    boolean matchesType(String id) {return types.contains(id);}
    boolean matchesName(String cleaned) {
        if(exact) return names.contains(cleaned);
        for(String target:names) if(cleaned.contains(target)) return true;
        return false;
    }
}
