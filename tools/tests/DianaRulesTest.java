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
        for(String id:DianaRules.DROPS) check(DianaRules.drop(DianaRules.product(id)).equals(id));
        check(DianaRules.product("ULTIMATE_CHIMERA;1").equals("ENCHANTMENT_ULTIMATE_CHIMERA_1"));
        check(DianaRules.drop("SHARD_SPHINX").equals("ATTRIBUTE_SHARD_BIG_GAME_HUNTER;1"));
        check(DianaRules.drop("SHARD_MINOTAUR").equals("ATTRIBUTE_SHARD_MYTHOLOGICAL_FORTUNE;1"));
        check(DianaRules.drop("SHARD_KING_MINOS").equals("ATTRIBUTE_SHARD_KING_OF_GREED;1"));
        check(DianaRules.drop("SHARD_HARPY").equals("ATTRIBUTE_SHARD_TREE_LURKER;1"));
        check(DianaRules.drop("SHARD_CRETAN_BULL").equals("ATTRIBUTE_SHARD_MYTHOLOGICAL_RESISTANCE;1"));
        check(DianaRules.drop("LOOTING_NEW:7").equals("LOOTING_NEW;7"));
        check(!DianaRules.DROPS.contains(DianaRules.drop("ENCHANTMENT_ULTIMATE_CHIMERA_2")));
        check(DianaRules.CHAIN.matcher("You dug out a Griffin Burrow!").matches());
        check(!DianaRules.CHAIN.matcher("Party > Test: You dug out a Griffin Burrow! (1/4)").matches());
        var hint=new DianaRules.SpadePrompt();
        hint.schedule(1000);
        hint.tick(1750,true);
        check(!hint.visible(1750));
        hint.cancel(); // Spade cast before the timer.
        hint.tick(2100,true);
        check(!hint.visible(2100));
        hint.schedule(3000);
        hint.tick(4000,false); // A valid waypoint appeared.
        hint.tick(4100,true);
        check(!hint.visible(4100));
        hint.schedule(5000);
        hint.tick(6000,true);
        check(hint.visible(6000));
        hint.tick(7500,true);
        check(!hint.visible(7600));
        hint.schedule(7700);
        hint.tick(8700,true);
        check(!hint.visible(8700));
        hint.schedule(10000);
        hint.tick(11000,true);
        check(hint.visible(11000));
        hint.cancel();
        check(!hint.visible(11001));
        hint.schedule(15000);
        hint.tick(19000,true);
        check(!hint.visible(19000)); // No late prompt after tabbing back in.
        System.out.println("Diana event and warp checks passed");
    }
}
