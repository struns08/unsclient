package dev.uns.client;

import java.util.*;
import java.util.function.Predicate;
import java.util.function.ToIntFunction;
import net.minecraft.core.BlockPos;

/** Client-only voxel decisions; no world mutation or mining input is performed. */
final class MiningPreviewRules {
    static final int AIR=0,SOLID=-1,BREAK=1,REGENERATE=2;
    private static final int[][] SIDES={{-1,0,0},{1,0,0},{0,-1,0},{0,1,0},{0,0,-1},{0,0,1}};
    /** Skyblocker's Pickobulus 8³ snapshot, 6³ inner scan and Z/Y/X exposure order. */
    static List<BlockPos> pickobulus(BlockPos center,ToIntFunction<BlockPos> read) {
        int[][][] blocks=new int[8][8][8];
        for(int x=0;x<8;x++) for(int y=0;y<8;y++) for(int z=0;z<8;z++) blocks[x][y][z]=read.applyAsInt(center.offset(x-4,y-4,z-4));
        List<BlockPos> result=new ArrayList<>();
        for(int x=1;x<7;x++) for(int y=1;y<7;y++) for(int z=1;z<7;z++) {
            int state=blocks[x][y][z];
            if(state!=BREAK && state!=REGENERATE) continue;
            boolean exposed=false;
            for(int[] side:SIDES) if(blocks[x+side[0]][y+side[1]][z+side[2]]==AIR) {exposed=true;break;}
            if(!exposed) continue;
            result.add(center.offset(x-4,y-4,z-4));
            if(state==BREAK) blocks[x][y][z]=AIR;
        }
        return List.copyOf(result);
    }
    record Candidates(List<BlockPos> blocks,boolean limited) {}
    private record Step(BlockPos pos,int depth) {}
    /** Connected possible targets, not a prediction of the server's random selection. */
    static Candidates spread(BlockPos origin,int depth,int limit,Predicate<BlockPos> eligible) {
        depth=Math.clamp(depth,1,4);limit=Math.clamp(limit,1,128);
        var seen=new HashSet<BlockPos>();seen.add(origin);
        var queue=new ArrayDeque<Step>();queue.add(new Step(origin,0));
        var result=new ArrayList<BlockPos>();
        while(!queue.isEmpty()) {
            var step=queue.removeFirst();
            if(step.depth>=depth) continue;
            for(int[] side:SIDES) {
                var next=step.pos.offset(side[0],side[1],side[2]);
                if(!seen.add(next) || !eligible.test(next)) continue;
                if(result.size()==limit) return new Candidates(List.copyOf(result),true);
                result.add(next);queue.addLast(new Step(next,step.depth+1));
            }
        }
        return new Candidates(List.copyOf(result),false);
    }
    private MiningPreviewRules() {}
}
