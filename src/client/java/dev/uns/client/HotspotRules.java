package dev.uns.client;

import java.util.*;
import java.util.regex.Pattern;

final class HotspotRules {
    private static final Pattern LABEL=Pattern.compile("(?i)^(?:Hotspot|[+]\\d+(?:\\.\\d+)?%? (?:Sea Creature Chance|Fishing Speed|Double Hook Chance|Treasure Chance|Trophy Chance)|Chance of .+ Shard)$");
    static boolean label(String text) {return LABEL.matcher(SlayerMessages.clean(text)).matches();}
    static int color(float r,float g,float b) {return Math.round(Math.clamp(r,0,1)*255)<<16|Math.round(Math.clamp(g,0,1)*255)<<8|Math.round(Math.clamp(b,0,1)*255);}
    static float maxRadius(String island) {return switch(island) {case "CRIMSON_ISLE","TORRHUS_CANYON"->5;case "JERRYS_WORKSHOP","LOTUS_ATOLL","HUB"->4;default->3;};}
    static final class Samples {
        private final Map<Integer,Integer> votes=new HashMap<>();
        private int mode,count;
        void add(double distance,float max) {
            if(!Double.isFinite(distance) || distance<.5 || distance>max+.1) return;
            int bin=(int)Math.round(distance*2);int n=votes.merge(bin,1,Integer::sum);
            if(n>count) {mode=bin;count=n;}
        }
        float radius() {return count>=3?mode/2f:0;}
    }
    private HotspotRules() {}
}
