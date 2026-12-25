package dev.uns.client;

final class DianaRulesTest {
    static void check(boolean ok) { if(!ok) throw new AssertionError(); }
    public static void main(String[] args) {
        for(String mob:DianaRules.MOBS) {
            var match=DianaRules.SPAWN.matcher("Uh oh! You dug out a "+mob+"!");
            check(match.matches() && match.group(1).equals(mob));
        }
        check(DianaRules.SPAWN.matcher("Oi! You dug out Siamese Lynxes!").matches());
        check(!DianaRules.SPAWN.matcher("RARE DROP! You dug out a Griffin Feather!").matches());
        check(DianaRules.CHAIN.matcher("You finished the Griffin burrow chain! (8/8)").matches());
        check(DianaRules.COINS.matcher("Wow! You dug out 120,000 coins!").matches());
        var party=DianaRules.shared("Party > [MVP++] Test: x: -32, y: 72, z: -88 | Sphinx",false);
        check(party!=null && party.mob().equals("Sphinx") && party.x()==-32);
        String pub="[VIP] User: x: -2.3, y: 79, z: 8 | Minos Inquisitor";
        check(DianaRules.shared(pub,false)==null && DianaRules.shared(pub,true).mob().equals("Minos Inquisitor"));
        check(DianaRules.shared("Party > Test: A MINOS INQUISITOR has spawned near [Castle] at Coords 1 2 -3",false).z()==-3);
        check(DianaRules.shared("Party > Test: Rare Diana Mob dead!",false).dead());
        check(DianaRules.shared("Test: x: 1, y: 2, z: 3",true)==null);
        check(DianaRules.nearest(-250,130,45,200,10,w->false).command().equals("castle"));
        check(DianaRules.nearest(-250,130,45,20,10,w->false)==null);
        check(DianaRules.nearest(-250,130,45,45,10,"castle"::equals)==null);
        check(DianaRules.DROPS.contains("GRIFFIN_FEATHER") && DianaRules.DROPS.contains("ULTIMATE_CHIMERA;1"));
        System.out.println("Diana event and warp checks passed");
    }
}
