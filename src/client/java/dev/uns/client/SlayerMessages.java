package dev.uns.client;

import java.util.Locale;

/** Exact game-message recognition; formatting and scoreboard spacing do not affect it. */
final class SlayerMessages {
    static String clean(String raw) {return raw.replaceAll("§.","").replace('\u00a0',' ').replaceAll("[\\u200B-\\u200F\\uFEFF]","").strip();}
    static boolean completed(String raw) {String s=clean(raw).toUpperCase(Locale.ROOT);return s.equals("SLAYER QUEST COMPLETE!") || s.equals("BOSS SLAIN!") || s.equals("BOSS SLAIN") || s.equals("YOU COCOONED YOUR SLAYER BOSS");}
    static boolean failed(String raw) {String s=clean(raw);return s.equalsIgnoreCase("SLAYER QUEST FAILED!") || s.equalsIgnoreCase("Your Slayer Quest has been cancelled!");}
    static boolean spawned(String raw) {return clean(raw).matches("SLAYER BOSS! The .+ spawned!");}
    private SlayerMessages() {}
}
