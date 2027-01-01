package dev.uns.client;

import java.util.regex.Pattern;

/** Server page identities stay separate from editable display names. Page numbers are one-based. */
final class StorageNameRules {
    enum Kind {BACKPACK,ENDER_CHEST,RIFT_CHEST}
    record Page(Kind kind,int number) {
        Page {if(number<1 || number>99) throw new IllegalArgumentException("Storage page out of range");}
        String id() {return kind.name()+"."+number;}
        String original() {return switch(kind) {case BACKPACK->"Backpack ";case ENDER_CHEST->"Ender Chest ";case RIFT_CHEST->"Rift Ender Chest ";}+number;}
    }
    private static final Pattern ENTRY=Pattern.compile("(?i)^(Ender Chest Page|Backpack Slot)\\s+#?(\\d{1,2})(?:\\b.*)?$");
    private static final Pattern BACKPACK=Pattern.compile("(?i)^(?:[\\w '-]+ )?Backpack \\(Slot #?(\\d{1,2})\\)$");
    private static final Pattern ENDER=Pattern.compile("(?i)^Ender Chest \\((?:Page #?)?(\\d{1,2})(?:/\\d+)?\\)$");
    static String clean(String text) {return text.replaceAll("§.","").strip();}
    static Page entry(String name) {
        var m=ENTRY.matcher(clean(name));
        return m.matches()?page(m.group(1).toLowerCase(java.util.Locale.ROOT).startsWith("ender")?Kind.ENDER_CHEST:Kind.BACKPACK,m.group(2)):null;
    }
    static Page title(String name) {
        var b=BACKPACK.matcher(clean(name));if(b.matches()) return page(Kind.BACKPACK,b.group(1));
        var e=ENDER.matcher(clean(name));return e.matches()?page(Kind.ENDER_CHEST,e.group(1)):null;
    }
    private static Page page(Kind kind,String number) {
        try {return new Page(kind,Integer.parseInt(number));} catch(IllegalArgumentException ignored) {return null;}
    }
    static String alias(String text) {
        String value=clean(text).replaceAll("[\\p{Cc}\\p{Cf}]","").strip();
        int length=value.codePointCount(0,value.length());
        return length>48?value.substring(0,value.offsetByCodePoints(0,48)):value;
    }
    static String key(String accountProfile,Page page) {return "storageNames."+accountProfile+"."+page.id();}
    static String label(Page page,String name) {return name.isBlank()?page.original():name+" ("+page.original()+")";}
    private StorageNameRules() {}
}
