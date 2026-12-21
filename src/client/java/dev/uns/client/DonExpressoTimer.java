package dev.uns.client;

import java.util.List;
import java.util.regex.Pattern;

/** Read the server countdown, including the jump to one minute when the goal is reached. */
final class DonExpressoTimer {
    record Warning(String setting,int seconds) {
        String label() { return seconds==60?"1 minute":seconds+" seconds"; }
    }
    static final List<Warning> WARNINGS=List.of(
        new Warning("donExpresso1Min",60),new Warning("donExpresso45Sec",45),
        new Warning("donExpresso30Sec",30),new Warning("donExpresso10Sec",10));
    private static final Pattern FORMAT=Pattern.compile("§.|[\\u200B-\\u200F\\uFEFF]");
    private static final Pattern EVENT=Pattern.compile("(?i)\\b(?:don\\s*e[xs]presso|(?:mithril\\s*)?gourmand|tasty\\s+mithril)\\b");
    private static final Pattern UPCOMING=Pattern.compile("(?i)\\b(?:start(?:s|ing)?|begin(?:s|ning)?)\\s+in\\b");
    private static final Pattern CLOCK=Pattern.compile("(?<!\\d)(?:(\\d{1,2}):)?(\\d{1,2}):([0-5]\\d)(?!\\d)");
    private static final Pattern UNITS=Pattern.compile(
        "(?i)(?<![\\d/])(\\d{1,3})\\s*(?:m(?:in(?:ute)?s?)?(?:\\s*(\\d{1,2})\\s*s(?:ec(?:ond)?s?)?)?|(s(?:ec(?:ond)?s?)?))\\b");

    private int lowest=-1;
    private long lastSeen;

    static int seconds(String title) {
        String plain=FORMAT.matcher(title).replaceAll("").replace('\u00a0',' ').replace('\u202f',' ');
        if(!EVENT.matcher(plain).find() || UPCOMING.matcher(plain).find()) return -1;
        var clock=CLOCK.matcher(plain);
        if(clock.find()) {
            int hours=clock.group(1)==null?0:Integer.parseInt(clock.group(1));
            return hours*3600+Integer.parseInt(clock.group(2))*60+Integer.parseInt(clock.group(3));
        }
        var units=UNITS.matcher(plain);
        if(!units.find()) return -1;
        int value=Integer.parseInt(units.group(1));
        if(units.group(3)!=null) return value;
        return value*60+(units.group(2)==null?0:Integer.parseInt(units.group(2)));
    }

    Warning observe(int remaining,long nowSeconds) {
        if(remaining<0) return null;
        // Boss bars can be recreated or briefly disappear. Keep the last threshold across
        // these changes and re-arm when a fresh countdown starts, even with the same UUID.
        if(nowSeconds-lastSeen>90 || (lowest<=60 && remaining>65)) lowest=-1;
        lastSeen=nowSeconds;
        if(lowest>=0 && remaining>=lowest) return null;
        int previous=lowest;
        lowest=remaining;
        if(remaining==0) return null;
        for(var warning:WARNINGS) {
            int threshold=warning.seconds();
            if(previous>=0 && previous<=threshold) continue;
            // A late join or a long gap must not replay old warnings in a burst.
            if(remaining<=threshold && threshold-remaining<=2) return warning;
        }
        return null;
    }
}
