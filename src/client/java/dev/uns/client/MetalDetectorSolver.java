package dev.uns.client;

import java.util.*;
import java.util.regex.Pattern;
import net.minecraft.client.Minecraft;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.phys.Vec3;
import tech.thatgravyboat.skyblockapi.utils.extentions.ItemStackExtensionsKt;

/** Mines of Divan detector solver using the keeper offsets and treasure coordinates from Skyblocker. */
public final class MetalDetectorSolver {
    private static final Pattern DISTANCE=Pattern.compile("(?i)TREASURE:\\s*([0-9]+(?:\\.[0-9]+)?)\\s*m");
    private static final Map<String,BlockPos> KEEPERS=Map.of(
        "Gold",new BlockPos(3,0,-33),"Diamond",new BlockPos(33,0,3),
        "Emerald",new BlockPos(-3,0,33),"Lapis",new BlockPos(-33,0,-3));
    private static final int[][] OFFSETS={
        {-38,-22,26},{38,-22,-26},{-40,-22,18},{-41,-20,22},{-5,-21,16},
        {40,-22,-30},{-42,-20,-28},{-43,-22,-40},{42,-19,-41},{43,-21,-16},
        {-1,-22,-20},{6,-21,28},{7,-21,11},{7,-21,22},{-12,-21,-44},
        {12,-22,31},{12,-22,-22},{12,-21,7},{12,-21,-43},{-14,-21,43},
        {-14,-21,22},{-17,-21,20},{-20,-22,0},{1,-21,20},{19,-22,29},
        {20,-22,0},{20,-21,-26},{-23,-22,40},{22,-21,-14},{-24,-22,12},
        {23,-22,26},{23,-22,-39},{24,-22,27},{25,-22,17},{29,-21,-44},
        {-31,-21,-12},{-31,-21,-40},{30,-21,-25},{-32,-21,-40},{-36,-20,42},
        {-37,-21,-14},{-37,-21,-22},{23,-22,17}
    };
    private static net.minecraft.client.multiplayer.ClientLevel world;
    private static BlockPos center;
    private static List<BlockPos> candidates=List.of();
    private static boolean started,found;
    private static long lastKeeperScan,lastReadingAt,stableSince;
    private static double distance=-1;
    private static Vec3 readingPosition,lastChecked;
    private static int misses;
    private static boolean keeperHint;

    private static boolean active(Minecraft c) {
        return UnsClient.STATS.flag("metalDetectorSolver",false) && c.player!=null && c.level!=null
            && SkyblockContext.onSkyblock(c) && "Mines of Divan".equalsIgnoreCase(SkyblockContext.area(c));
    }
    private static boolean holding(Minecraft c) {
        return c.player!=null && "DWARVEN_METAL_DETECTOR".equals(
            ItemStackExtensionsKt.getSkyBlockId(c.player.getMainHandItem()));
    }
    static void reset() {
        candidates=List.of();started=found=false;distance=-1;readingPosition=lastChecked=null;
        stableSince=lastReadingAt=0;misses=0;
    }
    static void tick(Minecraft c) {
        if(world!=c.level) {world=c.level;center=null;keeperHint=false;lastKeeperScan=0;reset();}
        if(!active(c)) {center=null;keeperHint=false;lastKeeperScan=0;reset();return;}
        long now=System.nanoTime();
        if(center==null && now-lastKeeperScan>=1_000_000_000L) {
            lastKeeperScan=now;
            var search=c.player.getBoundingBox().inflate(100);
            for(var stand:c.level.getEntitiesOfClass(ArmorStand.class,search,ArmorStand::hasCustomName)) {
                String name=stand.getName().getString().replaceAll("§.","").strip();
                if(!name.startsWith("Keeper of ")) continue;
                BlockPos offset=KEEPERS.get(name.substring(10));
                if(offset!=null) {center=stand.blockPosition().offset(offset);reset();break;}
            }
        }
        if(!holding(c) || center==null || found || distance<0 || readingPosition==null
            || now-lastReadingAt>2_000_000_000L || now-stableSince<450_000_000L) return;
        Vec3 pos=c.player.position();
        if(pos.distanceToSqr(readingPosition)>.0025 || pos.equals(lastChecked)) return;
        lastChecked=pos;
        var pool=started?candidates:all();
        var matching=pool.stream().filter(p->Math.abs(pos.distanceTo(new Vec3(p.getX(),p.getY()+1,p.getZ()))-distance)<.25).toList();
        if(matching.isEmpty()) {
            if(++misses>=3) {reset();c.player.sendSystemMessage(ChatMessages.message("Metal detector reset. Move around and try again."));}
            return;
        }
        misses=0;started=true;candidates=matching;
        if(candidates.size()==1) {
            found=true;
            BlockPos p=candidates.getFirst();
            c.player.sendSystemMessage(ChatMessages.message("Treasure found at "+p.getX()+", "+p.getY()+", "+p.getZ()+"."));
        }
    }
    private static List<BlockPos> all() {
        var result=new ArrayList<BlockPos>(OFFSETS.length);
        for(int[] a:OFFSETS) result.add(center.offset(a[0],a[1],a[2]));
        return result;
    }
    public static void actionBar(String raw) {
        var c=Minecraft.getInstance();
        if(!active(c) || !holding(c) || found) return;
        var match=DISTANCE.matcher(raw.replaceAll("§.",""));
        if(!match.find()) return;
        if(center==null && !keeperHint) {
            keeperHint=true;
            c.player.sendSystemMessage(ChatMessages.message("Move close to a Keeper of the Mines to locate treasure."));
        }
        double value;
        try {value=Double.parseDouble(match.group(1));} catch(NumberFormatException e) {return;}
        if(value<0 || value>150) return;
        Vec3 pos=c.player.position();
        long now=System.nanoTime();
        if(readingPosition==null || pos.distanceToSqr(readingPosition)>.0025 || value!=distance)
            stableSince=now;
        readingPosition=pos;distance=value;lastReadingAt=now;
    }
    static void chat(String raw) {
        if(active(Minecraft.getInstance()) && raw.replaceAll("§.","").strip().matches("(?i)^You found .+ with your Metal Detector!.*")) reset();
    }
    static void render(GuiGraphicsExtractor g,DeltaTracker delta) {
        var c=Minecraft.getInstance();
        if(!active(c) || !holding(c)) return;
        for(var p:candidates)
            CommissionMarkers.drawWaypoint(g,found?"Treasure":"Possible treasure",p.getX(),p.getY(),p.getZ(),found?0xffffd14a:0xffb0b0b0);
    }
    private MetalDetectorSolver() {}
}
