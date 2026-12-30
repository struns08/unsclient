package dev.uns.client;

import java.util.Objects;
import net.minecraft.core.BlockPos;

/** Coalesces block-change bursts into one rebuild, with a bounded periodic fallback. */
final class SpreadPreviewCache {
    private static final long FALLBACK=100_000_000L;
    private BlockPos aim;
    private Object context;
    private long builtAt;
    private boolean dirty=true;
    boolean needsRefresh(BlockPos target,Object settings,long now) {
        return dirty || !Objects.equals(aim,target) || !Objects.equals(context,settings) || now-builtAt>=FALLBACK;
    }
    void rebuilt(BlockPos target,Object settings,long now) {
        aim=target==null?null:target.immutable();context=settings;builtAt=now;dirty=false;
    }
    void changed(BlockPos pos) {
        if(aim!=null && Math.abs(aim.getX()-pos.getX())+Math.abs(aim.getY()-pos.getY())+Math.abs(aim.getZ()-pos.getZ())<=4) dirty=true;
    }
    void clear() {aim=null;context=null;dirty=true;}
}
