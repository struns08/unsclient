package dev.uns.client.dungeon;

import static dev.uns.client.DungeonTools.*;
import static dev.uns.client.dungeon.DungeonManager.*;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;
import net.minecraft.client.Minecraft;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.protocol.game.ClientboundLevelParticlesPacket;
import net.minecraft.world.phys.Vec3;

/** Match a Secret Tracker cast to its particle trail, independently of room recognition. */
final class SecretCompass {
    private static final Pattern DISTANCE=Pattern.compile("There's a secret (\\d{1,3}) blocks?.*?(?:and (\\d{1,3}) blocks?.*)?[!.]$");
    private static final List<Vec3> trail=new ArrayList<>();
    private static long cast;
    private static Vec3 target;
    private static double distance;
    static void reset() {target=null;distance=0;cast=0;trail.clear();}
    static void use() {reset();cast=System.currentTimeMillis();}
    static void chat(String s) {
        if(s.equals("There are no missing secrets near you!")) {reset();return;}
        if(!on("secretCompass") || System.currentTimeMillis()-cast>3000) return;
        var m=DISTANCE.matcher(s);
        if(!m.matches()) return;
        distance=Math.hypot(Integer.parseInt(m.group(1)),m.group(2)==null?0:Integer.parseInt(m.group(2)));
        predict();
    }
    static void particle(ClientboundLevelParticlesPacket p) {
        if(!active() || cast==0 || System.currentTimeMillis()-cast>3000 || !on("secretCompass")
            || p.particle().getType()!=ParticleTypes.HAPPY_VILLAGER || p.count()!=1 ||
            p.xMaxSpeed()!=0 || p.yMaxSpeed()!=0 || p.zMaxSpeed()!=0 || trail.size()>=128) return;
        Vec3 point=new Vec3(p.x(),p.y(),p.z());
        if(trail.isEmpty()) {
            if(Minecraft.getInstance().player.getEyePosition().distanceToSqr(point)>16) return;
        } else {
            double d=point.distanceToSqr(trail.getLast());
            if(d>1 || d<1e-5) return;
        }
        trail.add(point);predict();
    }
    private static void predict() {
        if(distance<=0 || trail.size()<3) return;
        // Linear least squares along the ordered half-block steps.
        double mean=(trail.size()-1)*.5,denom=0;
        Vec3 center=Vec3.ZERO,slope=Vec3.ZERO;
        for(int i=0;i<trail.size();i++) {
            double dt=i-mean;
            center=center.add(trail.get(i));slope=slope.add(trail.get(i).scale(dt));denom+=dt*dt;
        }
        slope=slope.scale(1/denom);
        if(slope.length()<.1) return;
        target=center.scale(1d/trail.size()).subtract(slope.scale(mean)).add(slope.normalize().scale(distance));
    }
    static boolean draw() {
        if(target==null || !on("secretCompass")) return false;
        var d=Minecraft.getInstance().player.getEyePosition().distanceTo(target);
        if(d<1.5 || System.currentTimeMillis()-cast>60000) {reset();return false;}
        PrimitiveCollector.label("SECRET  "+Math.round(d)+"m",target,0xffff83ed,true);
        DRAW.submitLineFromCursor(target,new float[]{1,.5f,.9f},.85f,1.5f);
        return true;
    }
}
