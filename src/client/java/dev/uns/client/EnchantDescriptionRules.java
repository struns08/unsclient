package dev.uns.client;

import java.util.*;
import java.util.regex.Pattern;

/** Pure tooltip rules for SkyHanni-style enchant-description hiding. */
final class EnchantDescriptionRules {
    private static final Pattern ENCHANT=Pattern.compile("^([A-Za-z][A-Za-z '\\-]+?) ([IVXLCDM]+|[0-9]+)(?: [0-9][0-9,.]*[kKmMbB]?)?$");
    private static String id(String name) {return name.toLowerCase(Locale.ROOT).replace(' ','_').replace("'","");}
    private static boolean header(String line,Set<String> enchants) {
        String[] parts=line.strip().split(", ");
        boolean known=false;
        for(String part:parts) {
            var match=ENCHANT.matcher(part.strip());
            if(!match.matches()) return false;
            String name=id(match.group(1));
            known|=enchants.contains(name) || enchants.contains("ultimate_"+name);
            if(name.equals("gravity")) known|=enchants.contains("dragon_hunter");
            if(name.equals("duplex")) known|=enchants.contains("ultimate_reiterate");
            if(name.equals("vivacious_vitality")) known|=enchants.contains("ferocious_mana");
        }
        return known;
    }
    static boolean[] descriptions(List<String> lines,Set<String> enchants) {
        boolean[] remove=new boolean[lines.size()];
        if(enchants.isEmpty()) return remove;
        int start=-1,end=-1;
        // As in SkyHanni, operate only on the enchant section up to its blank separator.
        for(int i=0;i<lines.size();i++) {
            if(start<0) {if(header(lines.get(i),enchants)) start=i;}
            else if(lines.get(i).isBlank()) {end=i;break;}
        }
        if(start<0 || end<0) return remove; // Never strip an unbounded/unknown tooltip section.
        for(int i=start+1;i<end;i++) remove[i]=!header(lines.get(i),enchants);
        return remove;
    }
    private EnchantDescriptionRules() {}
}
