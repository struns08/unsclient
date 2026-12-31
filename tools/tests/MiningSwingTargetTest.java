package dev.uns.client;

final class MiningSwingTargetTest {
    private static void check(boolean value,String message){if(!value)throw new AssertionError(message);}
    public static void main(String[] args){
        var target=new MiningSwingTarget();Object world=new Object(),player=new Object(),drill=new Object();
        check(target.begin(world,player,100,3,drill),"first block starts one stroke");
        for(int tick=0;tick<100;tick++)check(!target.begin(world,player,100,3,drill),"holding the same block cannot reset every tick");
        check(target.begin(world,player,101,3,drill),"moving to the adjacent block restarts immediately");
        check(!target.begin(world,player,101,3,drill),"nested start/continue callbacks do not duplicate the reset");
        target.clear();
        check(target.begin(world,player,101,3,drill),"a completed/regenerated block at the same position starts a new stroke");
        target.clear();target.clear();
        check(target.begin(world,player,101,3,drill),"release and re-press start a new mining session");
        check(target.begin(world,player,101,4,drill),"a hotbar change cannot reuse another slot's stroke");
        check(target.begin(world,player,101,4,new Object()),"a different held item has its own stroke");
        check(target.begin(new Object(),player,101,4,drill),"same coordinates in a different world restart");
        check(target.begin(world,new Object(),101,4,drill),"respawning cannot reuse the old player's stroke");
        check(!target.belongsTo(world,player),"old player identity is no longer tracked");
        System.out.println("Mining swing target checks passed.");
    }
}
