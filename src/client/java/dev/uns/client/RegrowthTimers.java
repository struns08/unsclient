package dev.uns.client;

import java.util.*;
import net.minecraft.core.BlockPos;

/** Bounded monotonic timers. Adjacent sweep cuts merge into one tree marker. */
final class RegrowthTimers {
    record Tree(BlockPos anchor,String family,long cutAt,long readyAt) {}
    private final Map<BlockPos,Tree> trees=new LinkedHashMap<>();
    void cut(BlockPos pos,String family,long now,long duration) {
        for(Tree old:List.copyOf(trees.values())) {
            if(old.family.equals(family) && now-old.cutAt<=1500
                && Math.abs(old.anchor.getX()-pos.getX())<=6 && Math.abs(old.anchor.getZ()-pos.getZ())<=6
                && Math.abs(old.anchor.getY()-pos.getY())<=32) {
                trees.put(old.anchor,new Tree(old.anchor,family,now,now+duration));return;
            }
        }
        if(trees.size()>=128) trees.remove(trees.keySet().iterator().next());
        BlockPos anchor=pos.immutable();trees.put(anchor,new Tree(anchor,family,now,now+duration));
    }
    Tree restored(BlockPos pos) {return trees.remove(pos);}
    List<Tree> snapshot(long now) {trees.values().removeIf(tree->now>tree.readyAt+120000);return List.copyOf(trees.values());}
    void clear() {trees.clear();}
}
