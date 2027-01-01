package dev.uns.client;

import java.util.*;
import java.util.regex.Pattern;

/** Only parses a Vanquisher-labelled server counter, never combat XP or nearby deaths. */
final class VanquisherPityRules {
    static final int LIMIT=750;
    record Progress(double kills,boolean exact) {
        int remaining() {return Math.max(0,(int)Math.ceil(LIMIT-kills));}
        double fraction() {return Math.clamp(kills/LIMIT,0d,1d);}
    }
    private static final Pattern COUNT=Pattern.compile("(?<![\\d.])([\\d,]+)\\s*/\\s*([\\d,]+)(?![\\d.])");
    private static final Pattern PERCENT=Pattern.compile("(?<![\\d.])(\\d+(?:\\.\\d+)?)\\s*%");
    static String clean(String s) {return s.replaceAll("§.","").strip();}
    static Progress parse(List<String> lines,boolean labelledItem) {
        boolean section=labelledItem;
        int budget=labelledItem?lines.size():0;
        for(String raw:lines) {
            String line=clean(raw);
            if(line.toLowerCase(Locale.ROOT).contains("vanquisher")) {section=true;budget=5;}
            else if(section && !labelledItem && line.matches(".*[A-Za-z].*")
                    && !line.toLowerCase(Locale.ROOT).matches("(?:progress|pity|kills|killed|mob kills|pity progress)(?:\\s|:).*")) {section=false;}
            if(!section || budget--<=0) continue;
            var count=COUNT.matcher(line);
            if(count.find()) {
                try {
                    int value=Integer.parseInt(count.group(1).replace(",","")),goal=Integer.parseInt(count.group(2).replace(",",""));
                    if(goal==LIMIT && value>=0 && value<=goal) return new Progress(value,true);
                    if(goal==100 && value>=0 && value<=100) return new Progress(value*LIMIT/100d,false);
                } catch(NumberFormatException ignored) {}
            }
            var pct=PERCENT.matcher(line);
            if(pct.find()) {
                double value=Double.parseDouble(pct.group(1));
                // Ignore explanatory drop odds; only a progress line represents the counter.
                String lower=line.toLowerCase(Locale.ROOT);
                if(value<=100 && !lower.matches(".*(?:chance|odds|increase|spawn rate).*")) return new Progress(value*LIMIT/100d,false);
            }
        }
        return null;
    }
    private VanquisherPityRules() {}
}
