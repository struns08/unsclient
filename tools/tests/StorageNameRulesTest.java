package dev.uns.client;

import java.io.*;
import java.util.*;

public final class StorageNameRulesTest {
    private static int checks;
    private static void check(boolean value,String name) {checks++;if(!value)throw new AssertionError(name);}
    public static void main(String[] args) throws Exception {
        var bp=StorageNameRules.entry("§aBackpack Slot 2");
        check(bp!=null && bp.kind()==StorageNameRules.Kind.BACKPACK && bp.number()==2,"colored storage entry");
        check(bp.equals(StorageNameRules.title("§5Greater Backpack (Slot #2)")),"storage and opened-page identity match");
        var ec=StorageNameRules.entry("Ender Chest Page 3");
        check(ec.equals(StorageNameRules.title("Ender Chest (3/9)")),"Ender Chest title identity");
        check(ec.equals(StorageNameRules.title("Ender Chest (Page 3)")),"alternate Ender Chest title");
        check(StorageNameRules.entry("My Backpack Slot 2") == null,"avoid loose name match");
        check(StorageNameRules.entry("Backpack Slot 0") == null,"invalid page zero");
        check(StorageNameRules.title("Greater Backpack") == null,"unidentified backpack item cannot rename a page");
        check(StorageNameRules.entry("Ender Chest Page 100") == null,"invalid page length");
        check(StorageNameRules.alias("  §cMining\n\tGear  ").equals("MiningGear"),"safe plain name");
        check(StorageNameRules.alias(" ").isEmpty(),"blank restores original");
        String unicode="💎".repeat(60);
        String trimmed=StorageNameRules.alias(unicode);
        check(trimmed.codePointCount(0,trimmed.length())==48 && !Character.isHighSurrogate(trimmed.charAt(trimmed.length()-1)),"truncate without splitting Unicode");
        var keys=new HashSet<String>();
        var stored=new Properties();
        for(String account:List.of("accountA","accountB")) for(String profile:List.of("profileA","profileB"))
            for(var kind:StorageNameRules.Kind.values()) for(int number=1;number<=18;number++) {
                var page=new StorageNameRules.Page(kind,number);
                String key=StorageNameRules.key(account+"."+profile,page);
                check(keys.add(key),"names isolated by account/profile/type/page");
                stored.setProperty(key,"Gear");
            }
        var saved=new ByteArrayOutputStream();stored.store(saved,"test");
        var reloaded=new Properties();reloaded.load(new ByteArrayInputStream(saved.toByteArray()));
        check(stored.equals(reloaded),"names survive saving and reloading");
        check(!StorageNameRules.label(bp,"Gear").equals(StorageNameRules.label(ec,"Gear")),"same alias doesn't merge separate page locations");
        check(StorageNameRules.label(bp,"").equals("Backpack 2"),"original label restored");
        System.out.println("Storage names: "+checks+" checks passed.");
    }
}
