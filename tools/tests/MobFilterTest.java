package dev.uns.client;

/** Standalone regression tests for the shared outline and glow lists. */
final class MobFilterTest {
    private static void check(boolean value,String message) {
        if(!value) throw new AssertionError(message);
    }

    public static void main(String[] args) {
        MobFilter outline=new MobFilter(),glow=new MobFilter();
        String names="  Zealot, , Shellwise,";
        String types="Enderman, minecraft:CREEPER, Cave Spider, mod:custom_mob";
        outline.update(names,types,false);
        glow.update("Wolf","zombie",true);
        String zealot=MobFilter.cleanName("§8[Lv55] §dZealot §a13,000/13,000❤");
        String bruiser=MobFilter.cleanName("[Lv100] Zealot Bruiser 65k♥");
        check(outline.matchesName(bruiser),"partial name with level and health");
        check(!outline.matchesName(""),"empty entries must never match");
        check(outline.matchesType("minecraft:enderman"),"default namespace");
        check(outline.matchesType("minecraft:creeper"),"explicit namespace");
        check(outline.matchesType("minecraft:cave_spider"),"spaces in mob type");
        check(outline.matchesType("mod:custom_mob"),"custom namespace");
        check(!outline.matchesType("mod:enderman"),"namespace differs");
        check(!outline.matchesType("minecraft:spider"),"type is always exact");
        outline.update(names,types,true);
        check(outline.matchesName(zealot) && !outline.matchesName(bruiser),"changing exact mode");
        check(outline.matchesName(MobFilter.cleanName("§cShellwise 1.5M\uE010")),"second entry");
        check(!glow.matchesName(zealot) && !glow.matchesType("minecraft:enderman"),"independent filters");
        outline.update("",types,false);
        check(!outline.hasNames() && outline.matchesType("minecraft:creeper"),"type only");
        outline.update(names,"",false);
        check(outline.matchesName(bruiser) && !outline.hasTypes(),"name only");
        outline.update(" , ",",",false);
        check(!outline.hasNames() && !outline.hasTypes(),"clearing both lists");
        check(glow.matchesType("minecraft:zombie") && glow.matchesName("wolf"),"unrelated settings retained");
        System.out.println("Mob filter checks passed.");
    }
}
