package dev.uns.client;

import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.protocol.game.ClientboundLevelParticlesPacket;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4d;
import org.joml.Vector4d;

/** SkyHanni's particle signatures, cubic spade fit and direction/range test for the arrow. */
final class DianaBurrows {
    enum Kind {
        START("Start","startColor",5), MOB("Mob","mobColor",2), TREASURE("Treasure","treasureColor",1),
        GUESS("Guess","guessColor",4);
        final String label,key;
        final int tint;
        Kind(String label,String key,int tint) {this.label=label;this.key=key;this.tint=tint;}
        int color() {return Diana.color(key,tint);}
    }
    record Mark(Kind kind,long time,List<BlockPos> alternatives) {}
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
    private long cast,arrowUntil;
    private BlockPos moving;
    private int low,high;

    void reset(boolean clear) {
        path.clear();arrow.clear();signals.clear();dug.clear();moving=null;cast=arrowUntil=0;
        if(clear) markers.clear();
    }
    void useSpade(long now) {
        if(now-cast<250) return;
        cast=now;path.clear();moving=null;
    }
    boolean fitting(long now) {return now-cast<600 && path.size()<6;}
    void dug(BlockPos pos,boolean finished,long now) {
        if(pos!=null) {
            dug.put(pos,now);signals.remove(pos);
            markers.keySet().removeIf(p->p.distSqr(pos)<=4);
        }
        arrow.clear();
        arrowUntil=!finished && Diana.flag("guess",false) && Diana.flag("arrow",true)?now+750:0;
    }
    void tick(long now,boolean holding) {
        if(arrowUntil!=0 && now>arrowUntil) {arrowUntil=0;warn();}
        dug.values().removeIf(t->now-t>5000);
        signals.values().removeIf(s->now-s.seen>800);
        markers.entrySet().removeIf(e->now-e.getValue().time>1_800_000
            || (holding && e.getValue().kind!=Kind.GUESS && now-e.getValue().time>1600
                && Minecraft.getInstance().player.position().closerThan(Vec3.atCenterOf(e.getKey()),12)));
    }
    private void warn() {
        if(Diana.flag("warnFail",true)) Diana.title("Use Spade");
    }
    private void addGuess(BlockPos pos,List<BlockPos> other,long now) {
        if(dug.containsKey(pos)) return;
        if(!Diana.flag("multi",true)) markers.values().removeIf(m->m.kind==Kind.GUESS);
        if(markers.entrySet().stream().anyMatch(e->e.getValue().kind!=Kind.GUESS && e.getKey().distSqr(pos)<=4)) return;
        markers.put(pos,new Mark(Kind.GUESS,now,other));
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
                && now-cast<3000 && path.size()<100) {
            if(!path.isEmpty() && (!path.getLast().closerThan(point,3.01) || path.contains(point))) return;
            path.add(point);
            var end=fit(path);
            if(end==null || end.y<0 || end.y>255 || !end.closerThan(path.getFirst(),650)) return;
            if(moving!=null && markers.containsKey(moving) && markers.get(moving).kind==Kind.GUESS) markers.remove(moving);
            moving=BlockPos.containing(end.add(0,-.5,0));
            addGuess(moving,List.of(),now);
            return;
        }
        if(type==ParticleTypes.DUST && p.count()==0 && close(speed,1f) && now<=arrowUntil && arrow.size()<60
                && point.closerThan(Minecraft.getInstance().player.position(),6)) {
            if(p.xDist()==0 && p.yDist()==128 && p.zDist()==0) {low=0;high=117;}
            else if(p.xDist()==255 && p.yDist()==255 && p.zDist()==0) {low=112;high=282;}
            else if(p.xDist()==255 && p.yDist()==0 && p.zDist()==0) {low=281;high=600;}
            else return;
            if(arrow.add(point) && arrow.size()>=22) detectArrow(now);
            return;
        }
        if(!Diana.flag("nearby",false)) return;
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
        if(dug.containsKey(pos)) return;
        Signal s=signals.computeIfAbsent(pos,k->new Signal());
        s.seen=now;
        if(enchant) s.enchant=true;else s.kind=kind;
        if(s.enchant && s.kind!=null) {
            markers.entrySet().removeIf(e->e.getValue().kind==Kind.GUESS && e.getKey().distSqr(pos)<=4);
            markers.put(pos,new Mark(s.kind,now,List.of()));
        }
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
        for(var p:arrow) if(point.distanceToSqr(p)>1e-8 && point.closerThan(p,.12001)) count++;
        return count;
    }
    private void detectArrow(long now) {
        // Twenty collinear samples form the shaft. The head has two extra particles.
        for(var base:arrow) for(var tip:arrow) {
            Vec3 diff=tip.subtract(base);
            if(diff.lengthSqr()<.25) continue;
            Vec3 step=diff.scale(1.0/19);
            if(step.lengthSqr()>.01441 || neighbors(base.add(step))!=2 || neighbors(tip.subtract(step))!=4) continue;
            boolean shaft=true;
            for(int i=1;i<19;i++) {
                Vec3 sample=base.add(step.scale(i));
                if(arrow.stream().noneMatch(p->p.closerThan(sample,.01))) {shaft=false;break;}
            }
            if(!shaft) continue;
            Vec3 origin=base.add(0,-1.5,0),direction=diff.normalize();
            arrowUntil=0;
            var options=candidates(origin,direction);
            if(options.isEmpty()) warn();
            else addGuess(options.getFirst(),List.copyOf(options.subList(1,options.size())),now);
            return;
        }
    }
    private List<BlockPos> candidates(Vec3 origin,Vec3 direction) {
        var world=Minecraft.getInstance().level;
        List<BlockPos> options=new ArrayList<>();
        double best=Double.POSITIVE_INFINITY;
        double axis=Math.max(Math.abs(direction.x),Math.max(Math.abs(direction.y),Math.abs(direction.z)));
        for(int i=1;i<=axis*(high+1);i++) {
            double distance=i/axis;
            if(distance<low || distance>high+1) continue;
            var pos=BlockPos.containing(origin.add(direction.scale(distance)));
            if(pos.getY()<40 || pos.getY()>220 || dug.containsKey(pos)) continue;
            if(world.hasChunkAt(pos) && (!world.getBlockState(pos).is(Blocks.GRASS_BLOCK)
                    || !world.getBlockState(pos.above()).canBeReplaced())) continue;
            double error=Math.round(Vec3.atCenterOf(pos).subtract(origin).cross(direction).length()*50_000_000/distance);
            if(error<best) {options.clear();best=error;}
            if(error==best) options.add(pos);
        }
        return options;
    }
}
