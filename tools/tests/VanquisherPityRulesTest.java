package dev.uns.client;

import java.util.*;

public final class VanquisherPityRulesTest {
    private static int checks;
    private static void check(boolean b,String name) {checks++;if(!b)throw new AssertionError(name);}
    public static void main(String[] args) {
        var p=VanquisherPityRules.parse(List.of("§5Vanquisher: §a480 / 750"),false);
        check(p!=null && p.exact() && p.kills()==480 && p.remaining()==270,"authoritative count");
        p=VanquisherPityRules.parse(List.of("Vanquisher:","Progress: 64.0%"),false);
        check(p!=null && !p.exact() && p.kills()==480 && p.remaining()==270,"percentage estimate");
        p=VanquisherPityRules.parse(List.of("Vanquisher Pity","[||||] 100%"),false);
        check(p!=null && p.remaining()==0 && p.fraction()==1,"guaranteed next kill");
        p=VanquisherPityRules.parse(List.of("Progress: 75 / 750"),true);
        check(p!=null && p.exact() && p.remaining()==675,"individual Vanquisher menu lore");
        check(VanquisherPityRules.parse(List.of("Zealot: 125 / 400"),false)==null,"unrelated count");
        check(VanquisherPityRules.parse(List.of("Vanquisher:","Zealots: 50%"),false)==null,"next widget entry");
        check(VanquisherPityRules.parse(List.of("Vanquisher:","Zealots","Progress: 50%"),false)==null,"unpunctuated next entry");
        check(VanquisherPityRules.parse(List.of("Increases Vanquisher spawn chance by 10%"),true)==null,"ignore explanatory chance");
        check(VanquisherPityRules.parse(List.of("Vanquisher: 751 / 750"),false)==null,"invalid count");
        check(VanquisherPityRules.parse(List.of("Vanquisher: 101%"),false)==null,"invalid percent");
        check(VanquisherPityRules.parse(List.of("Vanquisher: 750 / 750"),false).remaining()==0,"pity ceiling");
        for(int i=0;i<=750;i++) {
            p=VanquisherPityRules.parse(List.of("Vanquisher: "+i+"/750"),false);
            check(p!=null && p.exact() && p.remaining()==750-i,"every exact counter "+i);
        }
        System.out.println("Vanquisher pity: "+checks+" checks passed.");
    }
}
