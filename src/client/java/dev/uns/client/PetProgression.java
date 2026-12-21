package dev.uns.client;

import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** Pet XP thresholds derived from the NEU pets constants. */
final class PetProgression {
    private static final int[] LEVEL_COSTS={
        100,110,120,130,145,160,175,190,210,230,250,275,300,330,360,400,440,490,540,600,
        660,730,800,880,960,1050,1150,1260,1380,1510,1650,1800,1960,2130,2310,2500,2700,2920,
        3160,3420,3700,4000,4350,4750,5200,5700,6300,7000,7800,8700,9700,10800,12000,13300,
        14700,16200,17800,19500,21300,23200,25200,27400,29800,32400,35200,38200,41400,44800,
        48400,52200,56200,60400,64800,69400,74200,79200,84700,90700,97200,104200,111700,119700,
        128200,137200,146700,156700,167700,179700,192700,206700,221700,237700,254700,272700,291700,
        311700,333700,357700,383700,411700,441700,476700,516700,561700,611700,666700,726700,791700,
        861700,936700,1016700,1101700,1191700,1286700,1386700,1496700,1616700,1746700,1886700
    };
    private static final Map<String,Integer> RARITY_OFFSETS=Map.of(
        "COMMON",0,"UNCOMMON",6,"RARE",11,"EPIC",16,
        "LEGENDARY",20,"MYTHIC",20,"SPECIAL",20,"VERY_SPECIAL",20
    );
    private static final Set<String> EXTENDED_PETS=Set.of("GOLDEN_DRAGON","JADE_DRAGON","ROSE_DRAGON");
    private static final int DRAGON_LEVEL_COST=1_886_700;

    record Progress(int level,int maxLevel,double xpIntoLevel,double xpToNextLevel,double totalXp,boolean maxed) {
        double fraction() {
            return maxed?1:Math.max(0,Math.min(1,xpIntoLevel/xpToNextLevel));
        }
    }

    static Progress calculate(String type,String rarity,double totalXp) {
        if(type==null || rarity==null || !Double.isFinite(totalXp) || totalXp<0) return null;
        String normalizedType=type.toUpperCase(Locale.ROOT);
        String normalizedRarity=rarity.toUpperCase(Locale.ROOT);
        int offset=normalizedType.equals("BINGO")?0:RARITY_OFFSETS.getOrDefault(normalizedRarity,-1);
        if(offset<0 || offset+99>LEVEL_COSTS.length) return null;

        int maxLevel=EXTENDED_PETS.contains(normalizedType)?200:100;
        int level=1;
        double remaining=totalXp;
        for(int i=offset;i<offset+99;i++) {
            int cost=LEVEL_COSTS[i];
            if(remaining<cost) return new Progress(level,maxLevel,remaining,cost,totalXp,false);
            remaining-=cost;
            level++;
        }
        if(maxLevel==200) {
            for(int i=0;i<100;i++) {
                if(remaining<DRAGON_LEVEL_COST)
                    return new Progress(level,maxLevel,remaining,DRAGON_LEVEL_COST,totalXp,false);
                remaining-=DRAGON_LEVEL_COST;
                level++;
            }
        }
        return new Progress(maxLevel,maxLevel,0,0,totalXp,true);
    }

    private PetProgression() {}
}
