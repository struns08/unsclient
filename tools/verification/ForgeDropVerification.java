package dev.uns.client;

import java.util.Objects;
import net.minecraft.network.chat.Component;

/** Exercises the actual title formatter with server-reported and absent Magic Find. */
public final class ForgeDropVerification {
    private static int checks;
    private static void equal(Object actual,Object expected,String name){checks++;if(!Objects.equals(actual,expected))throw new AssertionError(name+": "+actual+" != "+expected);}
    public static void main(String[] args){
        for(String raw:new String[]{
            "CRAZY RARE DROP! (Judgement Core) (+170% Magic Find)",
            "CRAZY RARE DROP! (Judgement Core) (+170\uE01A Magic Find)",
            "CRAZY RARE DROP! (Judgement Core) (+170\uE01A)"}){
            var drop=DropRecordRules.parse(raw,"Player").orElseThrow();
            equal(RareDropTitle.caption("CRAZY RARE DROP!",Component.literal(drop.name()),drop.count(),drop.magicFind(),Component.literal(" "+RareDropTitle.earnedPriceCaption(1000000d))).getString(),
                "CRAZY RARE DROP! (Judgement Core) (+170% Magic Find) (+1,000,000 coins)","real message becomes exact requested title");
        }
        equal(RareDropTitle.caption(Component.literal("Glacite Jewel"),1,"",Component.literal(" (+2,000 coins)")).getString(),"Glacite Jewel (+2,000 coins)","no unavailable Magic Find placeholder");
        equal(RareDropTitle.caption(Component.literal("Goblin Egg"),2,"+74% Magic Find",Component.literal(" (+4,000 coins)")).getString(),"2x Goblin Egg (+74% Magic Find) (+4,000 coins)","quantity then Magic Find then gold-price text");
        equal(RareDropTitle.earnedPriceCaption(null),"(Price unavailable)","unavailable prices never fabricate a sale value");
        System.out.println("Forge/drop title integration: "+checks+" checks passed.");
    }
}
