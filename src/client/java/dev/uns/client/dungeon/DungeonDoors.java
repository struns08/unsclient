package dev.uns.client.dungeon;

import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import static dev.uns.client.DungeonTools.*;
import static dev.uns.client.dungeon.DungeonManager.*;

/** Order locks along the path to Blood. Fall back to the reachable frontier during chunk loading. */
final class DungeonDoors {
    record Edge(int from,int to,int color,BlockPos pos,boolean wide) {}
    private static final List<Edge> next=new ArrayList<>();
    private static final Set<BlockPos> mimicChests=new HashSet<>();
    static void reset() {next.clear();mimicChests.clear();}
    static void update(Minecraft mc,DungeonLayout map) {
        next.clear();
        if(on("doorHighlight.enableDoorHighlight") && !API.getBloodOpened()) {
            var here=RoomIndex.tile(mc.player.blockPosition());
            var start=map.cell((here.getX()-DungeonLayout.FIRST)/32,(here.getZ()-DungeonLayout.FIRST)/32);
            if(start!=null) {
                int max=number("doorsAhead",2,11);
                for(var edge:route(map,start,10)) {
                    if(next.size()>=max) break;
                    double dx=mc.player.getX()-edge.pos.getX(),dz=mc.player.getZ()-edge.pos.getZ();
                    if(dx*dx+dz*dz>25) next.add(edge);
                }
            }
        }
        if(on("scanMimic") && (floor.endsWith("6") || floor7()) && !DungeonRun.stats.mimic && ticks%10==1) scanMimic(mc,map);
    }
    static List<Edge> route(DungeonLayout map,DungeonLayout.Cell start,int limit) {
        var queue=new ArrayDeque<DungeonLayout.Cell>();
        var reached=new boolean[36];
        var prev=new Edge[36];
        var locks=new ArrayList<Edge>();
        queue.add(start);reached[start.index()]=true;
        while(!queue.isEmpty()) {
            var a=queue.remove();
            if(a.color()==18) {
                locks.clear();
                for(var e=prev[a.index()];e!=null;e=prev[e.from]) if(e.color==119 || e.color==18) locks.addFirst(e);
                break;
            }
            for(var dir:net.minecraft.core.Direction.Plane.HORIZONTAL) {
                int dx=dir.getStepX(),dz=dir.getStepZ();
                var b=map.cell(a.col+dx,a.row+dz);
                if(b==null || reached[b.index()]) continue;
                int color=dx==1?a.eastDoor:dx==-1?b.eastDoor:dz==1?a.southDoor:b.southDoor;
                if(color==0 && !a.joins(b)) continue;
                var edge=new Edge(a.index(),b.index(),color,a.center.offset(16*dx,69,16*dz),dz!=0);
                if(color==18 || color==119) locks.add(edge);
                reached[b.index()]=true;prev[b.index()]=edge;queue.add(b);
            }
        }
        return locks.subList(0,Math.min(limit,locks.size()));
    }
    private static void scanMimic(Minecraft mc,DungeonLayout map) {
        Map<DungeonLayout.Cell,List<BlockPos>> chests=new HashMap<>();
        for(var c:map.cells) {
            c.mimic=false;
            if(c.definition==null || c.color()!=63) continue;
            for(int dx=-1;dx<=1;dx++) for(int dz=-1;dz<=1;dz++) {
                var chunk=DungeonLayout.loaded(mc.level,c.center.offset(dx*16,0,dz*16));
                if(chunk==null) continue;
                for(var e:chunk.getBlockEntities().entrySet()) {
                    if(!e.getValue().getBlockState().is(Blocks.TRAPPED_CHEST) || !RoomIndex.tile(e.getKey()).equals(c.center)) continue;
                    chests.computeIfAbsent(c.leader,k->new ArrayList<>()).add(e.getKey());
                }
            }
        }
        for(var p:mimicChests) if(DungeonLayout.loaded(mc.level,p)!=null && mc.level.getBlockState(p).isAir()) {
            if(on("showMimic")) DungeonRun.local("Mimic chest opened");
            DungeonRun.bonus("Mimic",true);
            mimicChests.clear();return;
        }
        for(var entry:chests.entrySet()) {
            var room=entry.getKey();
            if(room.definition==null || entry.getValue().size()<=room.definition.trappedChests()) continue;
            for(var c:map.cells) if(c.leader==room) c.mimic=true;
            mimicChests.addAll(entry.getValue());
        }
    }
    static void draw() {
        if(!on("doorHighlight.enableDoorHighlight") || isInBoss()) return;
        int style=number("doorStyle",0,3);
        for(var door:next) {
            boolean key=door.color==18?API.getBloodKeys()>0:API.getWitherKeys()>0;
            int color=key && on("greenKey")?0xff54ed75:DungeonMap.tint("doorColor",door.color==18?0xffff4444:0xffcc66ff);
            var box=AABB.ofSize(Vec3.atCenterOf(door.pos).add(0,1.5,0),door.wide?3:1,4,door.wide?1:3);
            if(style!=0) Gizmos.cuboid(box,GizmoStyle.fill((color&0xffffff)|0x55000000)).setAlwaysOnTop();
            if(style!=1) Gizmos.cuboid(box,GizmoStyle.stroke(color,3)).setAlwaysOnTop();
        }
    }
}
