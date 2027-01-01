package dev.uns.client.dungeon;

public final class SecretCountRulesTest {
    private static int checks;
    private static void check(boolean value,String name){checks++;if(!value)throw new AssertionError(name);}
    public static void main(String[] args){
        check(!SecretCountRules.accept(3,3,5,1000,true),"previous room's full count cannot hide all secrets in a different-size room");
        check(!SecretCountRules.accept(3,3,3,0,true),"same-count previous-room packet ignored during transition");
        check(!SecretCountRules.accept(3,3,3,249,true),"full settle interval required");
        check(SecretCountRules.accept(3,3,3,250,true),"valid full count accepted after room settles");
        check(!SecretCountRules.accept(3,3,3,1000,false),"packet ignored when player has already left matched room");
        check(SecretCountRules.accept(0,5,5,1000,true),"valid empty-room progress accepted");
        check(SecretCountRules.accept(2,5,5,1000,true),"valid partial progress accepted");
        check(SecretCountRules.accept(5,5,5,1000,true),"genuinely completed room can hide collected waypoints");
        check(!SecretCountRules.accept(0,0,0,1000,true),"unknown/zero totals do not complete a room");
        check(!SecretCountRules.accept(-1,5,5,1000,true),"negative progress rejected");
        check(!SecretCountRules.accept(6,5,5,1000,true),"progress above total rejected");
        check(!SecretCountRules.accept(1,5,5,-1,true),"out-of-order timing rejected");
        System.out.println("Dungeon secret counts: "+checks+" checks passed.");
    }
}
