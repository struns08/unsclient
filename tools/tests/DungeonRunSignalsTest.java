package dev.uns.client.dungeon;

public final class DungeonRunSignalsTest {
    private static int checks;
    private static void check(boolean b,String name){checks++;if(!b)throw new AssertionError(name);}
    public static void main(String[] args) {
        var state=new DungeonRunSignals();
        for(int i=0;i<1200;i++) {var s=state.update(true,true,false);check(!s.enterBoss()&&!s.complete(),"old boss/completion cannot end a new run");}
        var s=state.update(false,false,false);check(!s.enterBoss()&&!s.complete(),"API reset arms fresh transitions");
        s=state.update(false,true,false);check(!s.complete(),"completion without a boss cannot hide a clearing map");
        s=state.update(true,false,false);check(s.enterBoss()&&!s.complete(),"fresh boss transition");
        s=state.update(true,true,true);check(!s.enterBoss()&&s.complete(),"real boss completion");
        state.reset();s=state.update(true,true,false);check(!s.enterBoss()&&!s.complete(),"next world re-arms independently");
        for(String message:new String[]{"☠ You were defeated by a Crypt Lurker!","☠ You were defeated by a Zombie and became a ghost.","☠ Alex became a ghost.","Party > Alex: EXTRA STATS","Alex: ☠ Defeated Necron"})check(!DungeonRunSignals.finishMessage(message),"ordinary death/player text is not end of run");
        for(String message:new String[]{"☠ Defeated Necron in 5m 32s","☠ You were defeated!","EXTRA STATS"})check(DungeonRunSignals.finishMessage(message),"real run summary");
        System.out.println("Dungeon run signals: "+checks+" checks passed.");
    }
}
