package dev.uns.client;

import java.util.*;
import java.util.regex.Pattern;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;

/** Skyblocker's distance-shell search/keeper layout (LGPL-3.0, ebdab83),
 * with three-dimensional fallback and recovery from contradictory/stale readings.
 * All candidate positions are the air block directly above the treasure.
 * Runs on one solver worker; no live world objects are read by this class.
 */
final class MetalDetectorSearch {
    static final double TOLERANCE=.25,MAX_DISTANCE=150;
    private static final Pattern DISTANCE=Pattern.compile("(?iU)\\bTREASURE\\s*:\\s*(\\d+(?:[.,]\\d+)?)\\s*m\\b");
    private static final Pattern LOOT=Pattern.compile("(?i)^You found\\b.*\\bMetal Detector\\s*!.*$");
    static final Map<String,BlockPos> KEEPERS=Map.of("Gold",new BlockPos(3,0,-33),"Diamond",new BlockPos(33,0,3),"Emerald",new BlockPos(-3,0,33),"Lapis",new BlockPos(-33,0,-3));
    static final int[][] OFFSETS={
        {-38,-22,26},{38,-22,-26},{-40,-22,18},{-41,-20,22},{-5,-21,16},
        {40,-22,-30},{-42,-20,-28},{-43,-22,-40},{42,-19,-41},{43,-21,-16},
        {-1,-22,-20},{6,-21,28},{7,-21,11},{7,-21,22},{-12,-21,-44},
        {12,-22,31},{12,-22,-22},{12,-21,7},{12,-21,-43},{-14,-21,43},
        {-14,-21,22},{-17,-21,20},{-20,-22,0},{1,-21,20},{19,-22,29},
        {20,-22,0},{20,-21,-26},{-23,-22,40},{22,-21,-14},{-24,-22,12},
        {23,-22,26},{23,-22,-39},{24,-22,27},{25,-22,17},{29,-21,-44},
        {-31,-21,-12},{-31,-21,-40},{30,-21,-25},{-32,-21,-40},{-36,-20,42},
        {-37,-21,-14},{-37,-21,-22}
    };

    record Reading(Vec3 position,double distance){}
    record Result(List<BlockPos> candidates,int readings,boolean knownLayout,boolean recovered) {
        static Result empty(){return new Result(List.of(),0,false,false);}
    }
    private final ArrayDeque<Reading> readings=new ArrayDeque<>();
    private BlockPos center;
    private Result result=Result.empty();
    static String clean(String raw){return raw==null?"":raw.replaceAll("§.","").strip();}
    static double parseDistance(String raw){
        var matcher=DISTANCE.matcher(clean(raw));if(!matcher.find())return -1;
        try{double value=Double.parseDouble(matcher.group(1).replace(',','.'));return Double.isFinite(value)&&value>=0&&value<=MAX_DISTANCE?value:-1;}catch(NumberFormatException error){return -1;}
    }
    static boolean isLoot(String raw){return LOOT.matcher(clean(raw)).matches();}
    static BlockPos keeperCenter(String name,BlockPos keeper){
        String value=clean(name);if(!value.startsWith("Keeper of "))return null;
        var offset=KEEPERS.get(value.substring(10));return offset==null?null:keeper.offset(offset);
    }
    static List<BlockPos> known(BlockPos center){
        List<BlockPos> result=new ArrayList<>(OFFSETS.length);
        for(int[] offset:OFFSETS)result.add(center.offset(offset[0],offset[1]+1,offset[2]));return List.copyOf(result);
    }
    private static boolean matches(BlockPos point,Reading reading){return Math.abs(reading.position.distanceTo(Vec3.atLowerCornerOf(point))-reading.distance)<TOLERANCE;}
    private List<BlockPos> filter(List<BlockPos> pool){return pool.stream().filter(point->readings.stream().allMatch(reading->matches(point,reading))).toList();}
    Result accept(Vec3 position,double distance,BlockPos knownCenter,int minY,int maxY){
        if(position==null||!Double.isFinite(position.x)||!Double.isFinite(position.y)||!Double.isFinite(position.z)||!Double.isFinite(distance)||distance<0||distance>MAX_DISTANCE)return result;
        if(!Objects.equals(center,knownCenter)){center=knownCenter;readings.clear();}
        var latest=new Reading(position,distance);
        var previous=readings.peekLast();
        if(previous!=null&&previous.position.distanceToSqr(position)<.0025&&previous.distance==distance&&!result.candidates.isEmpty())return new Result(result.candidates,result.readings,result.knownLayout,false);
        readings.addLast(latest);while(readings.size()>6)readings.removeFirst();
        List<BlockPos> known=center==null?List.of():known(center);
        List<BlockPos> candidates=filter(known);boolean usedKnown=!candidates.isEmpty(),recovered=false;
        if(candidates.isEmpty())candidates=filter(shell(position,distance,minY,maxY));
        if(candidates.isEmpty()){
            recovered=true;readings.clear();readings.add(latest);
            candidates=filter(known);usedKnown=!candidates.isEmpty();
            if(candidates.isEmpty())candidates=shell(position,distance,minY,maxY);
        }
        result=new Result(List.copyOf(candidates),readings.size(),usedKnown,recovered);return result;
    }
    /** Enumerate only the thin sphere surface, not its volume. Y comes from the
     * distance equation, so the fallback also works on stairs and unequal heights.
     */
    static List<BlockPos> shell(Vec3 position,double distance,int minY,int maxY){
        Set<BlockPos> points=new LinkedHashSet<>();double low=Math.max(0,distance-TOLERANCE),high=distance+TOLERANCE;
        int x0=(int)Math.ceil(position.x-high),x1=(int)Math.floor(position.x+high),z0=(int)Math.ceil(position.z-high),z1=(int)Math.floor(position.z+high);
        for(int x=x0;x<=x1;x++){
            if(Thread.currentThread().isInterrupted())return List.of();
            double dx=x-position.x;
            for(int z=z0;z<=z1;z++){
                double dz=z-position.z,flat=dx*dx+dz*dz;if(flat>high*high)continue;
                double a=Math.sqrt(Math.max(0,low*low-flat)),b=Math.sqrt(Math.max(0,high*high-flat));
                addYs(points,position,distance,x,z,Math.max(minY,(int)Math.ceil(position.y+a)),Math.min(maxY,(int)Math.floor(position.y+b)));
                addYs(points,position,distance,x,z,Math.max(minY,(int)Math.ceil(position.y-b)),Math.min(maxY,(int)Math.floor(position.y-a)));
            }
        }
        return List.copyOf(points);
    }
    private static void addYs(Set<BlockPos> points,Vec3 position,double distance,int x,int z,int first,int last){
        for(int y=first;y<=last;y++){BlockPos point=new BlockPos(x,y,z);if(Math.abs(position.distanceTo(Vec3.atLowerCornerOf(point))-distance)<TOLERANCE)points.add(point);}
    }
}
