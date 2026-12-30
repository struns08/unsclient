package dev.uns.client;

import java.util.*;
import java.text.Normalizer;
import java.util.regex.Pattern;
import java.util.function.Predicate;

/** Pure tooltip rules for SkyHanni-style enchant-description hiding. */
final class EnchantDescriptionRules {
    private static final Pattern ENCHANT=Pattern.compile("^([A-Za-z][A-Za-z '\\-]+?) ([IVXLCDM]+|[0-9]+)(?: [0-9][0-9,.]*[kKmMbB]?)?$");
    // Some inventory overlays omit the blank separator before stats / other lore.
    // Treat property labels and menu sections as boundaries, never descriptions.
    private static final Pattern PROPERTY=Pattern.compile("^[^\\p{L}\\p{N}]*[\\p{L}][\\p{L} 0-9%()/'\\-]{0,64}:.*$");
    private static final Pattern FOOTER=Pattern.compile("^(?:COMMON|UNCOMMON|RARE|EPIC|LEGENDARY|MYTHIC|DIVINE|SPECIAL|VERY SPECIAL|SUPREME)(?: .*)?$");
    private static boolean boundary(String line) {
        return line.isBlank() || PROPERTY.matcher(line).matches() || FOOTER.matcher(line).matches()
            || line.matches("(?i)^(?:item stats|stats|breaking power(?: \\d+)?|(?:left|right|shift)[ -]click.*|click (?:to|here).*|requires .*)$");
    }
    private static String id(String name) {return name.toLowerCase(Locale.ROOT).replace(' ','_').replace("'","");}
    static String normalize(String line) {
        return Normalizer.normalize(line.replaceAll("§.",""),Normalizer.Form.NFKC).strip().replaceAll("\\s+"," ");
    }
    static Set<String> recognizedEnchants(List<String> lines,Predicate<String> knownName) {
        Set<String> result=new HashSet<>();
        for(String line:lines) for(String part:normalize(line).split(",\\s*(?=[A-Za-z])")) {
            var match=ENCHANT.matcher(part);
            if(match.matches() && knownName.test(match.group(1))) result.add(id(match.group(1)));
        }
        return result;
    }
    private static boolean header(String line,Set<String> enchants) {
        String[] parts=line.strip().split(",\\s*(?=[A-Za-z])");
        for(String part:parts) {
            var match=ENCHANT.matcher(part.strip());
            if(!match.matches()) return false;
            String name=id(match.group(1));
            boolean known=enchants.contains(name) || enchants.contains("ultimate_"+name);
            if(name.equals("gravity")) known|=enchants.contains("dragon_hunter");
            if(name.equals("duplex")) known|=enchants.contains("ultimate_reiterate");
            if(name.equals("vivacious_vitality")) known|=enchants.contains("ferocious_mana");
            if(!known) return false;
        }
        return true;
    }
    static boolean[] descriptions(List<String> lines,Set<String> enchants) {
        boolean[] remove=new boolean[lines.size()];
        if(enchants.isEmpty()) return remove;
        List<String> plain=lines.stream().map(EnchantDescriptionRules::normalize).toList();
        int start=-1;
        // Each separately spaced enchant section has its own bounds. A stats
        // boundary protects all following non-enchant lore until another header.
        for(int i=0;i<lines.size();i++) {
            if(header(plain.get(i),enchants)) {
                if(start<0) start=i;
            } else if(start>=0 && boundary(plain.get(i))) {
                for(int j=start+1;j<i;j++) remove[j]=!header(plain.get(j),enchants);
                start=-1;
            }
        }
        // An unbounded tail stays untouched: it may be unrelated menu lore.
        return remove;
    }
    private EnchantDescriptionRules() {}
}
