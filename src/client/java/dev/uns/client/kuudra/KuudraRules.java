package dev.uns.client.kuudra;

import java.util.List;
import net.minecraft.world.phys.Vec3;
import dev.uns.client.kuudra.KuudraUtil.Phase;
import dev.uns.client.kuudra.KuudraUtil.PickupSpot;

/** NoFrills' decision rules separated from event wiring so they can be verified without a game. */
public final class KuudraRules {
    public static Phase phase(boolean lair,List<String> lines) {
        if(lair) return Phase.Lair;
        for(String line:lines) {
            if(line.startsWith("Rescue supplies")) return Phase.Collect;
            if(line.startsWith("Protect Elle")) return Phase.Build;
            for(String prefix:List.of("Figure out how to","Charge Ballista or","Shoot Ballista at","Mine Kuudra's pods"))
                if(line.startsWith(prefix)) return Phase.DPS;
        }
        return Phase.Starting;
    }
    public static float health(Phase phase,float health) {
        if(phase==Phase.Lair) return 240_000_000f*(health/25_000f);
        return health==1024f?100_000f:health;
    }
    public static int healthColor(float ratio) {
        float value=Math.clamp(ratio,0,1);
        int red=Math.round(255*Math.min(1,2-value*2)),green=Math.round(255*Math.min(1,value*2));
        return 0xff000000|red<<16|green<<8;
    }
    public static String missing(PickupSpot pre,List<Vec3> supplies) {
        if(pre==null) return "";
        var secondary=PickupSpot.fromType(pre.secondary);
        boolean found=false,next=false;
        for(var pos:supplies) {
            var supply=new Vec3(pos.x,76,pos.z);
            if(pre.spot.distanceTo(supply)<pre.supplyDist) found=true;
            if(secondary!=null && secondary.spot.distanceTo(supply)<secondary.supplyDist) next=true;
        }
        if(!found) return "No "+pre.name+"!";
        return secondary!=null && !next?"No "+secondary.name+"!":"";
    }
    public static String priority(PickupSpot pre,String message) {
        if(pre==null) return "";
        String msg=message.toLowerCase(java.util.Locale.ROOT);
        if(!msg.startsWith("no ")) return "";
        var type=pre==PickupSpot.Triangle?KuudraUtil.SpotType.Triangle:pre==PickupSpot.X?KuudraUtil.SpotType.X:pre==PickupSpot.Equals?KuudraUtil.SpotType.Equals:pre==PickupSpot.Slash?KuudraUtil.SpotType.Slash:KuudraUtil.SpotType.None;
        if(PickupSpot.Shop.matches(msg)) return switch(type) {case Triangle,X->"Grab X Cannon";case Equals,Slash->"Grab Square, Place on Shop";default->"";};
        if(PickupSpot.Triangle.matches(msg)) return switch(type) {case Triangle->"Pull Square, Grab Shop";case X,Equals->"Grab X Cannon";case Slash->"Grab Square, Place on Triangle";default->"";};
        if(PickupSpot.Equals.matches(msg)) return switch(type) {case Triangle,X->"Grab X Cannon";case Equals->"Pull Square, Grab Shop";case Slash->"Grab Square, Place on Equals";default->"";};
        if(PickupSpot.Slash.matches(msg)) return switch(type) {case Triangle->"Grab Square, Place on Slash";case X,Equals->"Grab X Cannon";case Slash->"Pull Square, Grab Shop";default->"";};
        if(PickupSpot.Square.matches(msg)) return switch(type) {case Triangle,Equals->"Grab Shop";case X,Slash->"Grab X Cannon";default->"";};
        if(PickupSpot.XCannon.matches(msg)) return switch(type) {case Triangle,Equals->"Grab Shop";case Slash,X->"Grab Square, Place on X Cannon";default->"";};
        if(PickupSpot.X.matches(msg)) return switch(type) {case Triangle,Equals->"Grab X Cannon";case X->"Pull Square, Grab Shop";case Slash->"Grab Square, Place on X";default->"";};
        return "";
    }
    public static int starCost(int stars) {int cost=0;for(int i=1;i<=stars;i++) cost+=i>7?i*10-10:i*5+25;return cost;}
    private KuudraRules() {}
}
