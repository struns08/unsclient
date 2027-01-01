package dev.uns.client;

final class ForgeCloseSyncTimerTest {
    private static void check(boolean value,String name){if(!value)throw new AssertionError(name);}
    public static void main(String[] args){
        var timer=new ForgeCloseSyncTimer();
        timer.update(false,1000);check(!timer.due(100000),"gameplay without a menu never schedules a close upload");
        timer.update(true,2000);timer.update(true,3000);
        check(!timer.pending(),"no close upload while a menu is open");
        timer.update(false,4000);timer.update(false,8000);
        check(!timer.due(8999),"wait the full five seconds without pushing the deadline each tick");
        check(timer.due(9000),"due exactly five seconds after closing");
        check(timer.due(9500),"pending request survives an in-flight upload");
        timer.submitted(9500);check(!timer.due(20000),"one forced upload per close");
        timer.update(true,21000);timer.update(false,22000);timer.update(true,24000);
        check(!timer.due(27000),"reopening cancels the old close upload");
        timer.update(false,28000);check(!timer.due(32999) && timer.due(33000),"new close starts a fresh five-second wait");
        timer.clear();check(!timer.pending(),"world/profile/disabled resets discard pending uploads");
        timer.update(false,40000);check(!timer.pending(),"reset does not turn a stale open menu into another close");
        timer.update(true,50000);timer.update(true,51000);timer.update(true,52000);
        check(!timer.pending(),"moving between Skills, storage and client submenus does not schedule uploads");
        timer.update(false,53000);check(!timer.due(57999)&&timer.due(58000),"all menu types wait five seconds after returning to gameplay");
        timer.submitted(58000);timer.update(false,60000);check(!timer.pending(),"a closed menu causes only one upload");
        timer.update(true,61000);timer.update(false,62000);timer.submitted(64000);
        check(timer.pending() && timer.due(67000),"an earlier periodic or manual upload cannot swallow the five-second post-close sync");
        System.out.println("Menu close sync: 14 checks passed.");
    }
}
