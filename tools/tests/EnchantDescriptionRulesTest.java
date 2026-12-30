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
        check(List.of("Tool","Efficiency V","Grants +110 Mining Speed.","Mining Speed: +500","Mining Fortune: +100",""),Set.of("efficiency"),2);
        check(List.of("Sword","Sharpness V","Increases melee damage.","Damage: +100","Strength: +50",""),Set.of("sharpness"),2);
        check(List.of("Tool","Efficiency V","Grants speed.","Ability: Mining","Keep ability description.",""),Set.of("efficiency"),2);
        check(List.of("Tool","Efficiency V","Grants speed.","LEGENDARY PICKAXE"),Set.of("efficiency"),2);
        check(List.of("Tool","Efficiency V","Grants speed.","Right-click to view recipes!","More menu lore",""),Set.of("efficiency"),2);
        check(List.of("Tool","Efficiency V","Mining Speed: +500","Other stats",""),Set.of("efficiency"));
        check(List.of("Tool","Efficiency V","Grants speed.","⸕ Mining Speed: +500","☘ Mining Fortune: +100",""),Set.of("efficiency"),2);
        check(List.of("Tool","Efficiency V","Grants speed.","","Fortune III","Grants fortune.","","Mining Speed: +500"),Set.of("efficiency","fortune"),2,5);
        check(List.of("Tool","Efficiency V","Grants speed.","Mining Speed: +500","Fortune III","Grants fortune.","","Strength: +10"),Set.of("efficiency","fortune"),2,5);
        check(List.of("Tool","§9Efficiency\u00a0Ⅴ","Grants speed.",""),Set.of("efficiency"),2);
        check(List.of("Sword","Sharpness V,Critical VI","Improves damage.",""),Set.of("sharpness","critical"),2);
        // A single known enchant must not validate unrelated, unknown headings.
        check(List.of("Sword","Sharpness V, Unknown Stats VI","Keep this.",""),Set.of("sharpness"));
        List<String> preview=List.of("Preview","Efficiency V","Grants speed.","","Mining Speed: +500");
        Set<String> detected=EnchantDescriptionRules.recognizedEnchants(preview,name->name.equals("Efficiency"));
        check(preview,detected,2);
        check(preview,EnchantDescriptionRules.recognizedEnchants(preview,name->false));
        if(!EnchantDescriptionRules.normalize("§9Efficiency\u00a0Ⅴ").equals("Efficiency V")) throw new AssertionError("Enchantment normalization");
        System.out.println("Enchant description rules: 22 cases passed.");
    }
}
