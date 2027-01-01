package dev.uns.client.dungeon;

import java.util.UUID;
import static dev.uns.client.dungeon.DungeonSessionState.Island.*;

public final class DungeonSessionStateTest {
    private static int checks;
    private static void check(boolean value,String name){checks++;if(!value)throw new AssertionError(name);}
    public static void main(String[] args){
        var session=new DungeonSessionState();Object world=new Object();UUID profile=UUID.randomUUID();
        var state=session.update(world,profile,true,true,false,UNKNOWN,0);
        check(state.reset() && !state.active() && !state.entered(),"unconfirmed world does not start a run");
        state=session.update(world,profile,true,true,true,CATACOMBS,100);
        check(state.entered() && state.active() && state.reset(),"positive dungeon entry initializes once");
        state=session.update(world,profile,true,true,true,CATACOMBS,150);
        check(!state.reset() && !state.entered(),"steady state does not replace a map");
        for(int tick=0;tick<1200;tick++){
            state=session.update(world,null,true,true,false,UNKNOWN,200+tick*50L);
            check(state.active() && state.skyblock() && !state.reset(),"missing scoreboard/API/profile cannot wipe an active run");
        }
        state=session.update(world,profile,true,true,true,CATACOMBS,61000);
        check(state.active() && !state.reset() && !state.entered(),"signal recovery reuses map and secret history");
        state=session.update(world,profile,true,true,true,DUNGEON_HUB,62000);check(state.active() && !state.reset(),"one non-dungeon signal cannot wipe a run");
        state=session.update(world,profile,true,true,true,DUNGEON_HUB,63999);check(state.active() && !state.reset(),"exit must remain confirmed for full grace");
        state=session.update(world,profile,true,true,true,CATACOMBS,64000);check(state.active() && !state.reset(),"recovery cancels a pending exit");
        state=session.update(world,profile,true,false,false,UNKNOWN,65000);check(state.active() && !state.reset(),"temporary missing player preserves same-world session");
        state=session.update(world,profile,true,true,true,CATACOMBS,66000);check(state.active() && !state.reset(),"player recovery does not reinitialize dungeon");
        session.update(world,profile,true,true,true,OTHER,67000);session.update(world,profile,true,true,false,UNKNOWN,68000);
        state=session.update(world,profile,true,true,true,OTHER,69000);check(state.active(),"separate blips do not accumulate toward exit");
        state=session.update(world,profile,true,true,true,CATACOMBS,69100);check(state.active() && !state.reset(),"API island correction retains session");
        session.update(world,profile,true,true,true,DUNGEON_HUB,70000);
        state=session.update(world,profile,true,true,true,DUNGEON_HUB,72000);check(!state.active() && state.hub() && state.reset(),"real confirmed same-world exit clears run");
        state=session.update(world,profile,true,true,true,DUNGEON_HUB,72100);check(!state.reset(),"exit cleanup is not repeated every tick");
        state=session.update(world,profile,true,true,true,CATACOMBS,73000);check(state.entered() && state.reset(),"next run initializes after an exit");
        state=session.update(new Object(),profile,true,true,false,UNKNOWN,74000);check(state.reset() && !state.active(),"world transfer clears immediately even without API data");
        session.update(world,profile,true,true,true,CATACOMBS,75000);
        state=session.update(world,UUID.randomUUID(),true,true,true,CATACOMBS,76000);check(state.reset() && state.entered(),"profile switch cannot carry another run's rooms");
        state=session.update(world,profile,false,true,true,CATACOMBS,77000);check(state.reset() && !state.active() && !state.skyblock(),"explicit module disable clears immediately");
        state=session.update(world,profile,false,true,true,CATACOMBS,77100);check(!state.reset(),"disabled modules do not repeatedly clear caches");
        session.update(world,profile,true,true,true,CATACOMBS,78000);
        state=session.update(null,null,true,false,false,UNKNOWN,79000);check(state.reset() && !state.active(),"disconnect clears run immediately");
        session.update(world,profile,true,true,true,CATACOMBS,80000);session.clear();
        state=session.update(world,profile,true,true,true,CATACOMBS,80100);check(state.reset() && state.entered(),"explicit reset starts a genuinely new session");
        System.out.println("Dungeon session: "+checks+" checks passed.");
    }
}
