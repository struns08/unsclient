package dev.uns.client;

import java.util.List;

final class DropMagicFindTest {
    private static int checks;
    private static void equal(Object actual,Object expected,String name){checks++;if(!java.util.Objects.equals(actual,expected))throw new AssertionError(name+": "+actual+" != "+expected);}
    public static void main(String[] args){
        for(String bonus:List.of("(+170% Magic Find)","(+170%  Magic Find)","(+170% ✯ Magic Find)","(+170% \uE01A Magic Find)","(+170\uE01A Magic Find)","(+170\uE01A)","(+170✯)","(Magic Find \uE01A: +170%)","(+170%\u200B\u202FMagic\u202FFind)","(＋１７０％ Magic Find)")){
            String raw="CRAZY RARE DROP! (Judgement Core) "+bonus;
            equal(DropRecordRules.magicFind(raw),"+170% Magic Find","server Magic Find bonus "+bonus);
            var drop=DropRecordRules.parse(raw,"Player").orElseThrow();
            equal(drop.name(),"Judgement Core","bonus does not leak into item name");
        }
        equal(DropRecordRules.magicFind("RARE DROP! Goblin Egg (+55.5\uE01A)"),"+55.5% Magic Find","decimal private-font icon");
        var both=DropRecordRules.parse("PET DROP! (Elephant) (+170\uE01A Magic Find) (+20% Pet Luck)","Player").orElseThrow();
        equal(both.name(),"Elephant","multiple bonus groups stripped");equal(both.magicFind(),"+170% Magic Find","Pet Luck does not replace Magic Find");
        equal(DropRecordRules.magicFind("PET DROP! Elephant (+20% Pet Luck)"),"","Pet Luck alone is not Magic Find");
        equal(DropRecordRules.magicFind("RARE DROP! Glacite Jewel"),"","missing Magic Find is not fabricated");
        System.out.println("Drop Magic Find: "+checks+" checks passed.");
    }
}
