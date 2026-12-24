package dev.uns.client;

import java.util.*;

/** Run against the production rules without requiring a Minecraft instance. */
final class EnchantDescriptionRulesTest {
    private static void check(List<String> lore,Set<String> enchants,int... removed) {
        boolean[] result=EnchantDescriptionRules.descriptions(lore,enchants);
        Set<Integer> expected=new HashSet<>();for(int index:removed) expected.add(index);
        for(int i=0;i<result.length;i++) if(result[i]!=expected.contains(i))
            throw new AssertionError("Unexpected removal at "+i+": "+lore);
    }
    public static void main(String[] args) {
        check(List.of("Drill","Breaking Power 5","Mining Speed: +500","", "Flowstate III",
            "Consecutive blocks broken grant", "+3 Mining Speed.","Compact X","Gain +100 Mining Wisdom.",
            "Efficiency V","Grants +110 Mining Speed.","Fortune III","Grants +30 Mining Fortune.","", "Ability: Mining", "RIGHT CLICK"),
            Set.of("ultimate_flowstate","compact","efficiency","fortune"),5,6,8,10,12);
        check(List.of("Sword","Sharpness V, Critical VI","", "Ability: Wither Impact", "Deals damage."),Set.of("sharpness","critical"));
        check(List.of("Tool","Cultivating VII 1,625,381","Track crops.","", "LEGENDARY HOE"),Set.of("cultivating"),2);
        check(List.of("Tool","Gravity V","Deal damage.","", "Sword"),Set.of("dragon_hunter"),2);
        check(List.of("Tool","Efficiency V","Unknown unbounded tooltip"),Set.of("efficiency"));
        check(List.of("Tool","Breaking Power 5","Keep this lore.",""),Set.of("efficiency"));
        check(List.of("Tool","Efficiency V","Description.",""),Set.of());
        System.out.println("Enchant description rules: 7 cases passed.");
    }
}
