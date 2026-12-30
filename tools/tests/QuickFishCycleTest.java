package dev.uns.client;

/** Real cycle simulation: duplicate sounds, held/repeated ticks, lag and manual input. */
final class QuickFishCycleTest {
    private static int checks;
    private static void check(boolean value,String name) {checks++;if(!value) throw new AssertionError(name);}
    private static QuickFishCycle armed(Object hook) {
        var cycle=new QuickFishCycle();cycle.step(hook,true,0,100);return cycle;
    }
    public static void main(String[] args) {
        Object hook=new Object(),next=new Object();var cycle=new QuickFishCycle();
        cycle.step(hook,false,0,100);check(!cycle.bite(hook,1000),"Airborne hook cannot bite");
        cycle.step(hook,true,1000,100);check(!cycle.bite(hook,1749),"Fresh fluid-entry sound ignored");
        check(cycle.bite(hook,1750),"Settled hook accepts a bite");
        for(int i=0;i<200;i++) check(!cycle.bite(hook,1750+i),"Duplicate bite cannot queue another reel");
        check(cycle.step(hook,true,1750,100)==QuickFishCycle.Action.REEL,"One reel requested");
        for(int i=1;i<200;i++) check(cycle.step(hook,true,1750+i,100)==QuickFishCycle.Action.NONE,"Old hook never reeled repeatedly");
        check(cycle.step(null,false,1950,100)==QuickFishCycle.Action.NONE,"Wait for clear hook confirmation");
        check(cycle.consumeCatch(),"Removed hook records one catch");check(!cycle.consumeCatch(),"Catch cannot count twice");
        check(cycle.step(null,false,2000,100)==QuickFishCycle.Action.CAST,"Exactly one recast");
        for(int i=1;i<500;i++) {check(cycle.step(null,false,2000+i,100)==QuickFishCycle.Action.NONE,"No cast retries while acknowledgement pending");check(!cycle.bite(hook,2000+i),"Stale bite cannot interrupt pending recast");}
        cycle.step(next,true,2500,100);check(!cycle.bite(next,3499),"Recast cooldown protects new hook");check(cycle.bite(next,3500),"Fresh hook can catch after cooldown");
        var manual=armed(hook);manual.bite(hook,1000);manual.step(hook,true,1000,300);
        check(manual.step(next,true,1050,300)==QuickFishCycle.Action.NONE,"Manual recast prevents an extra automated cast");check(manual.consumeCatch(),"Manual supplied recast counts once");
        var gone=armed(hook);gone.bite(hook,1000);check(gone.step(null,false,1000,100)==QuickFishCycle.Action.NONE,"Vanished hook before reel does not cause a blind cast");
        var stuck=armed(hook);stuck.bite(hook,1000);stuck.step(hook,true,1000,100);
        check(stuck.step(hook,true,4000,100)==QuickFishCycle.Action.PAUSE,"Missing reel acknowledgement pauses");
        for(int i=0;i<1000;i++) check(stuck.step(hook,true,4001+i,100)==QuickFishCycle.Action.NONE && !stuck.bite(hook,4001+i),"Timeout never retries itself");
        var noSpawn=armed(hook);noSpawn.bite(hook,1000);noSpawn.step(hook,true,1000,100);noSpawn.step(null,false,1050,100);noSpawn.step(null,false,1100,100);
        check(noSpawn.step(null,false,4100,100)==QuickFishCycle.Action.PAUSE,"Missing recast acknowledgement pauses");
        check(noSpawn.step(null,false,10000,100)==QuickFishCycle.Action.NONE,"Rejected recast is not retried");
        noSpawn.step(next,true,11000,100);check(noSpawn.bite(next,12000),"A new manual hook recovers a paused cycle");
        var interrupted=armed(hook);interrupted.bite(hook,1000);interrupted.step(hook,true,1000,100);interrupted.cancel(null);
        check(interrupted.step(hook,true,5000,100)==QuickFishCycle.Action.NONE && !interrupted.bite(hook,6000),"Menu cancellation cannot reactivate the old hook");
        var transientClear=armed(hook);transientClear.bite(hook,1000);transientClear.step(hook,true,1000,100);transientClear.step(null,false,1100,100);transientClear.step(hook,true,1120,100);
        check(transientClear.step(null,false,1200,100)==QuickFishCycle.Action.NONE,"Transient null does not count as settled removal");
        check(transientClear.step(null,false,1250,100)==QuickFishCycle.Action.CAST,"Stable removal permits one cast");
        var repeated=new QuickFishCycle();int reels=0,casts=0,reported=0;
        Object current=new Object();long time=0;repeated.step(current,true,time,100);
        for(int n=0;n<20;n++) {
            time+=2000;check(repeated.bite(current,time),"Next confirmed cast accepts its own bite");
            for(int j=0;j<20;j++) check(!repeated.bite(current,time),"Repeated sounds on a cast stay consumed");
            if(repeated.step(current,true,time,100)==QuickFishCycle.Action.REEL) reels++;
            repeated.step(null,false,time+50,100);if(repeated.consumeCatch()) reported++;
            if(repeated.step(null,false,time+100,100)==QuickFishCycle.Action.CAST) casts++;
            current=new Object();repeated.step(current,true,time+150,100);
        }
        check(reels==20 && casts==20 && reported==20,"Twenty genuine catches produce exactly twenty reels and casts");
        System.out.println("Quick Fish cycle: "+checks+" checks passed.");
    }
}
