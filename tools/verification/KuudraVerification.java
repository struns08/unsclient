package dev.uns.client.kuudra;

import java.nio.file.*;
import java.util.*;
import net.minecraft.world.phys.Vec3;
import static dev.uns.client.kuudra.KuudraUtil.*;

/** Exercises the actual port's decisions without creating a Minecraft window. */
public final class KuudraVerification {
    private static int checks;
    private static void equal(Object actual,Object expected,String why) {
        checks++;if(!Objects.equals(actual,expected)) throw new AssertionError(why+": expected "+expected+", got "+actual);
    }
    private static void contains(String path,String fragment,String why) throws Exception {
        checks++;if(!Files.readString(Path.of(path)).contains(fragment)) throw new AssertionError(why);
    }
    public static void main(String[] args) throws Exception {
        equal(KuudraRules.phase(false,List.of()),Phase.Starting,"no stale phase without scoreboard");
        equal(KuudraRules.phase(false,List.of("Rescue supplies (4/6)")),Phase.Collect,"collect scoreboard");
        equal(KuudraRules.phase(false,List.of("Protect Elle (2/6)")),Phase.Build,"build scoreboard");
        for(String line:List.of("Figure out how to defeat Kuudra","Charge Ballista or stun Kuudra","Shoot Ballista at Kuudra","Mine Kuudra's pods!"))
            equal(KuudraRules.phase(false,List.of(line)),Phase.DPS,"DPS scoreboard: "+line);
        equal(KuudraRules.phase(true,List.of("Rescue supplies")),Phase.Lair,"lair overrides collection text");
        equal(KuudraRules.phase(false,List.of("not a Kuudra objective")),Phase.Starting,"unrecognized objective resets phase");
        equal(KuudraRules.health(Phase.DPS,1024),100000f,"Minecraft health sentinel");
        equal(KuudraRules.health(Phase.DPS,50000),50000f,"normal health unchanged");
        equal(KuudraRules.healthColor(1),0xff00ff00,"full health green");
        equal(KuudraRules.healthColor(.5f),0xffffff00,"half health yellow");
        equal(KuudraRules.healthColor(0),0xffff0000,"empty health red");
        for(int n=0;n<=100;n++) equal(KuudraRules.health(Phase.Lair,n*250f),240_000_000f*(n*250f/25000f),"Infernal health conversion "+n);
        equal(KuudraRules.missing(null,List.of()),"","unknown pre does not announce");
        var pres=List.of(PickupSpot.Triangle,PickupSpot.X,PickupSpot.Equals,PickupSpot.Slash);
        for(var pre:pres) {
            equal(KuudraRules.missing(pre,List.of()),"No "+pre.name+"!","missing primary has priority");
            var secondary=PickupSpot.fromType(pre.secondary);
            equal(KuudraRules.missing(pre,List.of(pre.spot)),secondary==null?"":"No "+secondary.name+"!","only announce missing secondary when primary exists");
            var supplies=new ArrayList<Vec3>();supplies.add(pre.spot);if(secondary!=null) supplies.add(secondary.spot);
            equal(KuudraRules.missing(pre,supplies),"","all relevant supplies present");
            equal(KuudraRules.priority(pre,"hello"),"","unrelated party message ignored");
            equal(KuudraRules.priority(pre,"no X"),"","requires upstream missing-supply format");
        }
        var missing=List.of(PickupSpot.Shop,PickupSpot.Triangle,PickupSpot.Equals,PickupSpot.Slash,PickupSpot.Square,PickupSpot.XCannon,PickupSpot.X);
        // Columns: Triangle, X, Equals, Slash. This is the upstream 7 x 4 routing table.
        String[][] expected={
            {"Grab X Cannon","Grab X Cannon","Grab Square, Place on Shop","Grab Square, Place on Shop"},
            {"Pull Square, Grab Shop","Grab X Cannon","Grab X Cannon","Grab Square, Place on Triangle"},
            {"Grab X Cannon","Grab X Cannon","Pull Square, Grab Shop","Grab Square, Place on Equals"},
            {"Grab Square, Place on Slash","Grab X Cannon","Grab X Cannon","Pull Square, Grab Shop"},
            {"Grab Shop","Grab X Cannon","Grab Shop","Grab X Cannon"},
            {"Grab Shop","Grab Square, Place on X Cannon","Grab Shop","Grab Square, Place on X Cannon"},
            {"Grab X Cannon","Pull Square, Grab Shop","Grab X Cannon","Grab Square, Place on X"}
        };
        for(int row=0;row<missing.size();row++) for(int col=0;col<pres.size();col++) {
            var pre=pres.get(col);String spot=missing.get(row).name;
            equal(KuudraRules.priority(pre,"No "+spot+"!"),expected[row][col],"priority "+pre.name+" / "+spot);
            equal(KuudraRules.priority(pre,"NO "+spot.toUpperCase(Locale.ROOT).replace(" ","")+"!"),expected[row][col],"compact/case-insensitive priority");
        }
        for(var type:SpotType.values()) equal(PickupSpot.fromType(type)==null,type==SpotType.None,"all pickup enum values mapped");
        int[] costs={0,30,65,105,150,200,255,315,385,465,555};
        for(int i=0;i<costs.length;i++) equal(KuudraRules.starCost(i),costs[i],"star essence cost "+i);
        equal(KuudraRules.priority(PickupSpot.Shop,"no X!"),"","secondary cannot become a pre");
        equal(KuudraRules.priority(null,"no X!"),"","unknown pre has no priority alert");
        String root="src/client/java/dev/uns/client/";
        contains(root+"kuudra/KuudraRuntime.java","clearScreen();screen=gui;","changed chests clear additive totals before processing");
        contains(root+"kuudra/KuudraRuntime.java","if(KuudraTools.playerMessage(raw)) return;","ordinary player chat cannot activate Fresh Tools");
        contains(root+"kuudra/KuudraRuntime.java","PARTY.matcher(text)","crate priority uses a party-format parser");
        contains(root+"kuudra/KuudraRuntime.java","if(freshTicks>0) freshTicks--;","Fresh Tools advances on the server clock");
        contains(root+"mixin/DungeonClockMixin.java","KuudraRuntime.serverTick(packet.getId())","server ping hook installed");
        contains(root+"mixin/ContainerScreenMixin.java","KuudraRuntime.update(","inventory updates installed");
        contains(root+"mixin/ContainerScreenMixin.java","KuudraRuntime.block(","shop click blocking installed");
        contains(root+"UnsClient.java","KuudraRuntime.init();","Kuudra initialized by the mod entrypoint");
        contains(root+"HudEditorScreen.java","case 29,30 -> KuudraTools.hudEnabled(index)","HUD editor respects enabled flags");
        contains(root+"kuudra/NoFrillsAPI.java","flag(\"kuudra.marketPrices\",false)","NPC prices remain the default");
        System.out.println("Kuudra verification: "+checks+" checks passed.");
    }
}
