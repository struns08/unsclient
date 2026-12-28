package dev.uns.client;

import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector4f;

/** Functional regressions from the upstream solver and real detector packet forms. */
public final class MetalDetectorVerification {
    private static int checks;
    private static void check(boolean valid,String message){checks++;if(!valid)throw new AssertionError(message);}
    private static double distance(Vec3 position,BlockPos air){return Math.round(position.distanceTo(Vec3.atLowerCornerOf(air))*10)/10d;}
    public static void main(String[] args){
        check(MetalDetectorSearch.parseDistance("§7§65,453/5,078❤     §a927§a❈ Defense     §3§lTREASURE: §b79.2m§r")==79.2,"Formatted action bar did not parse");
        check(MetalDetectorSearch.parseDistance("TREASURE: 10m")==10,"Whole-meter reading");
        check(MetalDetectorSearch.parseDistance("TREASURE: 9,5m")==9.5,"Decimal comma");
        for(String value:List.of("hello","TREASURE: NaNm","TREASURE: 151m","TREASURE: -2m"))check(MetalDetectorSearch.parseDistance(value)<0,"Invalid detector reading");
        for(String value:List.of("§aYou found §r§a☘ Flawed Jade Gemstone §r§8x4 §r§awith your §r§cMetal Detector§r§a!","§aYou found §r§dGemstone Powder §r§8x147 §r§awith your §r§cMetal Detector§r§a!","You found Scavenged Diamond Axe with your Metal Detector!"))check(MetalDetectorSearch.isLoot(value),"Loot message must start a fresh search");
        check(!MetalDetectorSearch.isLoot("[MVP+] 3v4s: You found Gemstone Powder with your Metal Detector!"),"Player chat must not look like a loot reset");
        check(!MetalDetectorSearch.isLoot("You found a treasure chest!"),"Other treasure system must not reset detector");
        check(MetalDetectorSearch.OFFSETS.length==42,"Skyblocker layout must contain exactly 42 offsets");
        for(var keeper:MetalDetectorSearch.KEEPERS.entrySet())check(MetalDetectorSearch.keeperCenter("§eKeeper of "+keeper.getKey(),BlockPos.ZERO).equals(keeper.getValue()),"Keeper center offset");
        check(MetalDetectorSearch.keeperCenter("Keeper of Unknown",BlockPos.ZERO)==null,"Unknown Keeper must not crash");
        var upstream=new MetalDetectorSearch();
        check(upstream.accept(new Vec3(0,0,0),10,null,0,0).candidates().size()==40,"Upstream fallback initial 40 candidates");
        check(upstream.accept(new Vec3(5,0,0),11.2,null,0,0).candidates().size()==2,"Upstream fallback narrows to two");
        check(upstream.accept(new Vec3(10,0,10),10,null,0,0).candidates().equals(List.of(new BlockPos(0,0,10))),"Upstream fallback resolves exact treasure");
        check(new MetalDetectorSearch().accept(new Vec3(10,1,10),24.9,BlockPos.ZERO,-64,255).candidates().equals(List.of(new BlockPos(1,-20,20))),"Upstream known-center fixture");
        // Brute-force oracle: compare the fast 3D shell with every lattice point.
        Vec3 sphere=new Vec3(1.25,3.5,-2.75);double radius=4.2;
        Set<BlockPos> brute=new HashSet<>();
        for(int x=-5;x<=7;x++)for(int y=-3;y<=10;y++)for(int z=-9;z<=4;z++){
            var point=new BlockPos(x,y,z);if(Math.abs(sphere.distanceTo(Vec3.atLowerCornerOf(point))-radius)<.25)brute.add(point);
        }
        check(new HashSet<>(MetalDetectorSearch.shell(sphere,radius,-3,10)).equals(brute),"Fast shell differs from full 3D geometry");
        BlockPos center=new BlockPos(650,90,600);
        for(BlockPos target:MetalDetectorSearch.known(center)){
            var search=new MetalDetectorSearch();MetalDetectorSearch.Result result=null;
            for(Vec3 relative:List.of(new Vec3(0,-18,0),new Vec3(30,-19,30),new Vec3(-30,-18,25),new Vec3(25,-17,-30))){
                Vec3 player=relative.add(center.getX(),center.getY(),center.getZ());
                result=search.accept(player,distance(player,target),center,0,255);
                check(result.candidates().contains(target),"Known-layout reading lost the true chest");
            }
            check(result.candidates().size()==1,"Known layout did not uniquely solve "+target);
        }
        var fallback=new MetalDetectorSearch();BlockPos buried=new BlockPos(17,62,-9);MetalDetectorSearch.Result result=null;
        var positions=List.of(new Vec3(0,65,0),new Vec3(5,65,20),new Vec3(30,66,5),new Vec3(8,69,-20),new Vec3(24,64,-15),new Vec3(12,65,-4));
        for(var player:positions){result=fallback.accept(player,distance(player,buried),null,0,(int)Math.floor(player.y));check(result.candidates().contains(buried),"No-Keeper search lost a chest below unequal player heights");}
        check(result.candidates().equals(List.of(buried)),"No-Keeper 3D search failed to resolve");
        var wrong=fallback.accept(new Vec3(0,65,0),1,null,0,65);
        check(wrong.recovered(),"Contradictory reading must recover instead of freezing");
        for(var player:positions)result=fallback.accept(player,distance(player,buried),null,0,(int)Math.floor(player.y));
        check(result.candidates().contains(buried),"Search did not recover after a stale packet");
        var newCenter=center.offset(100,10,-100);var next=MetalDetectorSearch.known(newCenter).getFirst();var player=new Vec3(760,91,510);
        check(fallback.accept(player,distance(player,next),newCenter,0,255).candidates().contains(next),"Changing lobby/center retained stale locations");
        var readings=new MetalDetectorReadings();long t=1_000_000_000L;Vec3 standing=new Vec3(10,65,10);
        readings.observe(standing,20,t);check(readings.take(standing,t+249_000_000L,false)==null,"Reading accepted before stabilization");
        check(readings.take(standing,t+250_000_000L,false)!=null,"Stable initial reading never starts search");
        check(readings.take(standing,t+600_000_000L,false)==null,"Repeated sample must not launch frame-by-frame work");
        check(readings.take(standing,t+600_000_000L,true)!=null,"Failed reading cannot retry the same position (old freeze bug)");
        check(readings.take(standing,t+2_100_000_000L,true)==null,"Expired reading accepted");
        Vec3 moved=standing.add(1,0,0);readings.observe(moved,19,t+3_000_000_000L);
        check(readings.take(moved,t+3_200_000_000L,false)==null,"Moving sample was not stabilized");
        check(readings.take(moved,t+3_300_000_000L,false)!=null,"Search did not resume after moving");
        readings.retry();check(readings.take(moved,t+3_600_000_000L,false)!=null,"Keeper discovery failed to retry latest reading");
        readings.clear(t+4_000_000_000L,500_000_000L);readings.observe(standing,20,t+4_100_000_000L);
        check(readings.distance()<0,"Old treasure reading leaked through loot cooldown");
        readings.observe(standing,20,t+4_600_000_000L);
        check(readings.take(standing,t+4_900_000_000L,false)!=null,"Next treasure failed to start after reset");
        for(var clip:List.of(new Vector4f(0,0,0,1),new Vector4f(8,2,0,1),new Vector4f(-8,-2,0,1),new Vector4f(0,0,0,-1),new Vector4f(1,.3f,0,-1))){
            var end=MetalDetectorOverlay.tracerEnd(1280,720,clip);check(end!=null&&Float.isFinite(end.x())&&Float.isFinite(end.y()),"Invalid tracer geometry");
            check(end.x()>=0&&end.x()<=1280&&end.y()>=0&&end.y()<=720,"Offscreen/behind tracer escaped the viewport");
        }
        check(MetalDetectorOverlay.tracerEnd(1280,720,new Vector4f(Float.NaN,0,0,1))==null,"Non-finite tracer was accepted");
        long before=System.nanoTime();int worst=MetalDetectorSearch.shell(new Vec3(.3,100,.7),150,0,100).size();
        check(worst>0&&worst<200000,"Fallback search is not bounded");
        System.out.println("PASS: "+checks+" detector checks: upstream cases, all 42 chest locations, 3D fallback, stale recovery, stabilization, repeat treasures and offscreen tracers.");
        System.out.println("Largest fallback: "+worst+" candidates in "+((System.nanoTime()-before)/1_000_000)+"ms on the solver worker.");
    }
}
