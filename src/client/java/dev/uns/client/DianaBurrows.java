package dev.uns.client;

import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.protocol.game.ClientboundLevelParticlesPacket;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4d;
import org.joml.Vector4d;

/** SkyHanni's particle signatures, cubic spade fit and direction/range test for the arrow. */
final class DianaBurrows {
    enum Kind {
        START("Start","startColor",5,0xff55ff55), MOB("Mob","mobColor",2,0xffff5555),
        TREASURE("Treasure","treasureColor",1,0xffffaa00), GUESS("Guess","guessColor",6,0xffffffff);
        final String label,key;
        final int tint,defaultColor;
        Kind(String label,String key,int tint,int defaultColor) {
            this.label=label;this.key=key;this.tint=tint;this.defaultColor=defaultColor;
        }
        int color() {
            int selected=Diana.option(key,tint,VisualFeatures.PALETTE.length);
            return selected==tint?defaultColor:VisualFeatures.color(selected);
        }
    }
    record Mark(Kind kind,long time,List<BlockPos> alternatives,boolean spade) {
        boolean visible() {return kind==Kind.GUESS?Diana.flag("guess",false):Diana.flag("nearby",false);}
    }
    // SkyHanni-REPO misc/IslandType, HUB. Keep predictions inside the playable island.
    private static final AABB HUB=new AABB(-296,0,-272,207,256,223);
    private static final class Signal {
        long seen;
        boolean enchant;
        Kind kind;
    }
    final Map<BlockPos,Mark> markers=new LinkedHashMap<>();
    private final Map<BlockPos,Signal> signals=new HashMap<>();
    private final Map<BlockPos,Long> dug=new HashMap<>();
    private final List<Vec3> path=new ArrayList<>();
    private final Set<Vec3> arrow=new LinkedHashSet<>();
    private final DianaRules.SpadePrompt hint=new DianaRules.SpadePrompt();
    private long cast,lastLava,holdingSince,arrowStart,arrowUntil;
    private BlockPos moving,originBlock,defenders;
    private long defendersUntil;
    private int low,high;
    private boolean finishedChain;

    void reset(boolean clear) {
        path.clear();signals.clear();dug.clear();moving=null;cast=lastLava=holdingSince=0;
        cancelHint();hint.reset();clearDefenders();
        if(clear) markers.clear();
    }
    void cancelHint() {
        arrow.clear();originBlock=null;arrowUntil=0;hint.cancel();
    }
    void useSpade(long now) {
        cancelHint();
        if((lastLava!=0 && now-lastLava<200) || (cast!=0 && now-cast<250)) return;
        cast=now;path.clear();moving=null;
    }
    boolean fitting(long now) {return cast!=0 && now-cast<600 && path.size()<6;}
    boolean prompt(long now) {
        return hint.visible(now) && Diana.flag("guess",false) && Diana.flag(finishedChain?"warnChain":"warnFail",true);
    }
    void defenders(BlockPos pos,long now) {
        cancelHint();
        if(pos==null || dug.containsKey(pos)) return;
        clearDefenders();
        defenders=pos;defendersUntil=now+75_000;
        markers.put(pos,new Mark(Kind.MOB,now,List.of(),false));
    }
    void clearDefenders() {
        if(defenders!=null) markers.remove(defenders);
        defenders=null;
    }
    boolean defending() {return defenders!=null;}
    void dug(BlockPos pos,boolean finished,long clickedAt,long now) {
        if(pos==null) {hint.cancel();return;}
        if(dug.containsKey(pos)) return;
        clearDefenders();
        dug.put(pos,now);signals.remove(pos);
        markers.keySet().removeIf(p->p.distSqr(pos)<(finished?10:1));
        // A new cast can already be in flight when the previous dig is acknowledged.
        if(cast!=0 && cast>=clickedAt) return;
        moving=null;cast=0;path.clear();
        finishedChain=finished;
        arrowUntil=0;
        if(!Diana.flag("guess",false) || (!finished && !Diana.flag("arrow",true))) {cancelHint();return;}
        hint.schedule(now);
        if(finished) {arrow.clear();return;}
        originBlock=pos;arrowUntil=now+500;
        // A full arrow can arrive in the same tick, just before the dig chat packet.
        if(now-arrowStart>500) arrow.clear();
        if(arrow.size()>=22) detectArrow(now);
    }
    void tick(long now,boolean holding) {
        if(now>=defendersUntil && defenders!=null) clearDefenders();
        if(!holding) {holdingSince=0;hint.cancel();}
        else if(holdingSince==0) holdingSince=now;
        dug.values().removeIf(t->now-t>5000);
        signals.values().removeIf(s->now-s.seen>500);
        var mc=Minecraft.getInstance();
        Vec3 player=mc.player.position();
        var retry=new ArrayList<Mark>();
        for(var it=markers.entrySet().iterator();it.hasNext();) {
            var e=it.next();
            var pos=e.getKey();
            var mark=e.getValue();
            if(pos.equals(defenders)) continue;
            if(now-mark.time>1_800_000) {it.remove();continue;}
            boolean invalid=mark.kind==Kind.GUESS && !mark.spade && !valid(pos);
            boolean missing=holding && now-holdingSince>1000 && now-mark.time>1000 && mc.level.hasChunkAt(pos)
                && player.closerThan(Vec3.atCenterOf(pos),30) && !signals.containsKey(pos);
            if(!invalid && !missing) continue;
            it.remove();
            if(!mark.alternatives.isEmpty()) retry.add(mark);
        }
        for(var mark:retry) addArrow(mark.alternatives,now);
        if(now>arrowUntil) arrowUntil=0;
        if(!Diana.flag("guess",false) || (!finishedChain && !Diana.flag("arrow",true))) {cancelHint();return;}
        if(hint.pending(now)) {
            boolean nearby=markers.entrySet().stream().anyMatch(e->e.getValue().visible()
                && player.closerThan(Vec3.atCenterOf(e.getKey()),90));
            hint.tick(now,!nearby && !defending() && Diana.flag(finishedChain?"warnChain":"warnFail",true));
        }
    }
    private static boolean valid(BlockPos pos) {
        var world=Minecraft.getInstance().level;
        if(!world.hasChunkAt(pos)) return true;
        if(!world.getBlockState(pos).is(Blocks.GRASS_BLOCK)) return false;
        var above=world.getBlockState(pos.above());
        return above.isAir() || above.is(BlockTags.LEAVES) || above.is(BlockTags.FLOWERS)
            || above.is(Blocks.SHORT_GRASS) || above.is(Blocks.TALL_GRASS) || above.is(Blocks.SPRUCE_FENCE);
    }
    private boolean plausible(BlockPos pos) {
        var center=Vec3.atCenterOf(pos);
        return HUB.contains(center) && !dug.containsKey(pos) && !center.closerThan(Minecraft.getInstance().player.position(),6);
    }
    private void addGuess(BlockPos pos,List<BlockPos> other,boolean spade,long now) {
        if(!plausible(pos)) return;
        hint.cancel();
        if(markers.entrySet().stream().anyMatch(e->e.getValue().kind!=Kind.GUESS && e.getValue().visible()
                && e.getKey().distSqr(pos)<(spade?2000:1))) return;
        markers.put(pos,new Mark(Kind.GUESS,now,other,spade));
    }
    private void addArrow(List<BlockPos> options,long now) {
        for(int i=0;i<options.size();i++) {
            BlockPos pos=options.get(i);
            if(!plausible(pos) || !valid(pos)) continue;
            addGuess(pos,List.copyOf(options.subList(i+1,options.size())),false,now);
            return;
        }
    }
    private static boolean close(float a,float b) {return Math.abs(a-b)<.005f;}
    void particle(ClientboundLevelParticlesPacket p,long now) {
        var type=p.particle().getType();
        if(type!=ParticleTypes.DRIPPING_LAVA && type!=ParticleTypes.DUST && type!=ParticleTypes.CRIT
                && type!=ParticleTypes.ENCHANT && type!=ParticleTypes.ENCHANTED_HIT) return;
        var point=new Vec3(p.x(),p.y(),p.z());
        float speed=p.xMaxSpeed();
        if(p.yMaxSpeed()!=speed || p.zMaxSpeed()!=speed) return;
        if(Diana.flag("guess",false) && type==ParticleTypes.DRIPPING_LAVA && p.count()==2 && close(speed,-.5f)
                && cast!=0 && now-cast<3000 && path.size()<100) {
            lastLava=now;cancelHint();
            if(!path.isEmpty() && (path.getLast().distanceToSqr(point)>9 || path.stream().anyMatch(v->v.distanceToSqr(point)<.0001))) return;
            path.add(point);
            var end=fit(path);
            if(end==null || !HUB.contains(end)) return;
            if(moving!=null && markers.containsKey(moving) && markers.get(moving).spade) markers.remove(moving);
            moving=BlockPos.containing(end.add(0,-.5,0));
            if(!Diana.flag("nearby",false)) {
                var confirmed=signals.entrySet().stream().filter(e->e.getValue().enchant && e.getValue().kind!=null)
                    .map(Map.Entry::getKey).filter(p0->p0.distSqr(moving)<2000)
                    .min(Comparator.comparingDouble(moving::distSqr)).orElse(null);
                if(confirmed!=null) {
                    markers.put(confirmed,new Mark(Kind.GUESS,now,List.of(),false));
                    return;
                }
            }
            addGuess(moving,List.of(),true,now);
            return;
        }
        if(type==ParticleTypes.DUST && p.count()==0 && close(speed,1f) && Diana.flag("guess",false)
                && Diana.flag("arrow",true) && point.closerThan(Minecraft.getInstance().player.position(),6)) {
            int min,max;
            if(p.xDist()==0 && p.yDist()==128 && p.zDist()==0) {min=0;max=117;}
            else if(p.xDist()==255 && p.yDist()==255 && p.zDist()==0) {min=112;max=282;}
            else if(p.xDist()==255 && p.yDist()==0 && p.zDist()==0) {min=281;max=600;}
            else return;
            if(arrow.isEmpty() || min!=low || now-arrowStart>500) {
                arrow.clear();low=min;high=max;arrowStart=now;
            }
            if(arrow.size()<60 && arrow.add(point) && arrow.size()>=22 && originBlock!=null && now<=arrowUntil) detectArrow(now);
            return;
        }
        boolean enchant=type==ParticleTypes.ENCHANT && p.count()==5 && close(speed,.05f) && close(p.yDist(),.4f);
        Kind kind=null;
        if(!enchant) {
            if(!close(speed,.01f) || !close(p.yDist(),.1f)) return;
            if(type==ParticleTypes.ENCHANTED_HIT && p.count()==4) kind=Kind.START;
            else if(type==ParticleTypes.CRIT && p.count()==3) kind=Kind.MOB;
            else if(type==ParticleTypes.DRIPPING_LAVA && p.count()==2) kind=Kind.TREASURE;
            else return;
        }
        float spread=kind==Kind.TREASURE?.35f:.5f;
        if(!close(p.xDist(),spread) || !close(p.zDist(),spread)) return;
        BlockPos pos=BlockPos.containing(point).below();
        if(dug.containsKey(pos) || !HUB.contains(point)) return;
        Signal s=signals.computeIfAbsent(pos,k->new Signal());
        s.seen=now;
        if(enchant) s.enchant=true;else s.kind=kind;
        if(!s.enchant || s.kind==null) return;
        // A real burrow takes precedence over a moving spade estimate. A tied
        // arrow candidate is also resolved as soon as its particles arrive.
        boolean matched=markers.entrySet().removeIf(e->e.getValue().kind==Kind.GUESS &&
            (e.getValue().spade && e.getKey().distSqr(pos)<2000 || e.getValue().alternatives.contains(pos)));
        if(Diana.flag("nearby",false)) markers.put(pos,new Mark(s.kind,now,List.of(),false));
        else if(matched || markers.containsKey(pos)) markers.put(pos,new Mark(Kind.GUESS,now,List.of(),false));
        else return;
        hint.cancel();
    }

    // Fit x,y,z against sample number, normalized to 0..1 for the normal equations.
    static Vec3 fit(List<Vec3> path) {
        if(path.size()<4) return null;
        Matrix4d gram=new Matrix4d().zero();
        Vector4d x=new Vector4d(0),y=new Vector4d(0),z=new Vector4d(0);
        for(int i=0;i<path.size();i++) {
            double t=i/(path.size()-1.0);
            Vec3 p=path.get(i);
            Vector4d basis=new Vector4d(1,t,t*t,t*t*t);
            for(int a=0;a<4;a++) for(int b=0;b<4;b++)
                gram.set(a,b,gram.get(a,b)+basis.get(a)*basis.get(b));
            x.fma(p.x,basis);y.fma(p.y,basis);z.fma(p.z,basis);
        }
        gram.invert();
        gram.transform(x);gram.transform(y);gram.transform(z);
        double horizontal=Math.hypot(x.y,z.y),length=Math.hypot(horizontal,y.y);
        if(length<1e-6) return null;
        double pitch=-Math.atan2(y.y,horizontal),min=-Math.PI/2,max=Math.PI/2;
        for(int i=0;i<50;i++) {
            double mid=(min+max)/2;
            if(Math.atan2(Math.sin(mid)-.75,Math.cos(mid))<pitch) min=mid;else max=mid;
        }
        double t=3*Math.sqrt(25-24*Math.sin((min+max)/2))/length;
        var basis=new Vector4d(1,t,t*t,t*t*t);
        return new Vec3(x.dot(basis),y.dot(basis),z.dot(basis));
    }
    private int neighbors(Vec3 point) {
        int count=0;
        for(var p:arrow) if(!point.equals(p) && point.distanceToSqr(p)<=.0144) count++;
        return count;
    }
    private void detectArrow(long now) {
        // The shaft has 20 collinear particles. Only the head has four neighbours.
        Vec3 origin=Vec3.atCenterOf(originBlock);
        for(var base:arrow) {
            if(!base.add(0,-1.5,0).closerThan(origin,.05)) continue;
            for(var second:arrow) {
                if(second.equals(base) || second.distanceToSqr(base)>.0144 || neighbors(second)!=2) continue;
                Vec3 direction=second.subtract(base).normalize();
                var shaft=arrow.stream().filter(p->p.subtract(base).cross(direction).lengthSqr()<.0001
                        && p.subtract(base).dot(direction)>=0)
                    .sorted(Comparator.comparingDouble(base::distanceToSqr)).limit(20).toList();
                if(shaft.size()!=20 || neighbors(shaft.get(18))!=4) continue;
                boolean gap=false;
                for(int i=1;i<20;i++) if(shaft.get(i-1).distanceToSqr(shaft.get(i))>.0144) {gap=true;break;}
                if(gap) continue;
                arrowUntil=0;arrow.clear();
                addArrow(candidates(origin,shaft.getLast().subtract(base).normalize()),now);
                return;
            }
        }
    }
    private List<BlockPos> candidates(Vec3 origin,Vec3 direction) {
        if(!HUB.contains(origin)) return List.of();
        var exit=HUB.clip(origin.add(direction.scale(1000)),origin);
        if(exit.isEmpty()) return List.of();
        double length=origin.distanceTo(exit.get());
        double axis=Double.POSITIVE_INFINITY;
        for(double a:new double[]{Math.abs(direction.x),Math.abs(direction.y),Math.abs(direction.z)})
            if(a*length>.9) axis=Math.min(axis,a);
        if(!Double.isFinite(axis)) return List.of();

        List<BlockPos> options=new ArrayList<>();
        long best=Long.MAX_VALUE;
        for(int i=1;i<=axis*length;i++) {
            double distance=i/axis;
            var pos=BlockPos.containing(origin.add(direction.scale(distance)));
            if(!HUB.contains(Vec3.atCenterOf(pos)) || dug.containsKey(pos) || !valid(pos)) continue;
            long error=Math.round(Vec3.atCenterOf(pos).subtract(origin).cross(direction).length()*50_000_000/distance);
            // The color selects between ties, never a less accurate point on the ray.
            if(error<best) {options.clear();best=error;}
            if(error==best && (int)distance>=low && (int)distance<=high && plausible(pos)) options.add(pos);
        }
        return options;
    }
}
