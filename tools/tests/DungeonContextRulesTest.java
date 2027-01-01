package dev.uns.client.dungeon;

import java.util.*;
import static dev.uns.client.dungeon.DungeonSessionState.Island.*;
public final class DungeonContextRulesTest {
    private static int checks;
    private static void check(boolean b,String name){checks++;if(!b)throw new AssertionError(name);}
    public static void main(String[] args) {
        check(DungeonContextRules.classify(OTHER,List.of("§c⏣ The Catacombs (F7)"))==CATACOMBS,"real sidebar beats wrong API island");
        check(DungeonContextRules.classify(DUNGEON_HUB,List.of("Cleared: 67%"))==CATACOMBS,"progress proves current dungeon");
        check(DungeonContextRules.classify(UNKNOWN,List.of("Dungeon Cleared: 93.2%"))==CATACOMBS,"unknown API with dungeon progress");
        check(DungeonContextRules.classify(OTHER,List.of())==UNKNOWN,"API-only wrong island cannot reset map");
        check(DungeonContextRules.classify(DUNGEON_HUB,List.of())==UNKNOWN,"API-only hub cannot reset map");
        check(DungeonContextRules.classify(CATACOMBS,List.of())==CATACOMBS,"normal API entry");
        check(DungeonContextRules.classify(CATACOMBS,List.of("⏣ Dungeon Hub"))==DUNGEON_HUB,"real exit beats stale dungeon API");
        var session=new DungeonSessionState();Object world=new Object();var profile=UUID.randomUUID();
        session.update(world,profile,true,true,true,CATACOMBS,0);
        for(int i=0;i<2400;i++) {
            var classified=DungeonContextRules.classify(i%2==0?OTHER:DUNGEON_HUB,i%3==0?List.of("⏣ The Catacombs (F7)"):List.of());
            var s=session.update(world,profile,true,true,true,classified,50L*i);
            check(s.active()&&!s.reset(),"multi-minute API flickers preserve map and room history");
        }
        session.update(world,profile,true,true,true,DungeonContextRules.classify(DUNGEON_HUB,List.of("⏣ Dungeon Hub")),130000);
        check(!session.update(world,profile,true,true,true,DungeonContextRules.classify(DUNGEON_HUB,List.of("⏣ Dungeon Hub")),132000).active(),"confirmed real exit still clears map");
        System.out.println("Dungeon context: "+checks+" checks passed.");
    }
}
