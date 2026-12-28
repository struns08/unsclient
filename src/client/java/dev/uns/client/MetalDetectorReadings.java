package dev.uns.client;

import net.minecraft.world.phys.Vec3;

/** Monotonic-clock stabilization. A bad sample never permanently blocks a position. */
final class MetalDetectorReadings {
    private static final long STABLE=250_000_000L,FRESH=2_000_000_000L;
    record Sample(Vec3 position,double distance){}
    private Vec3 anchor,position,processed;
    private double distance=-1,processedDistance=-1;
    private long changedAt,lastUpdate,lastProcess,pauseUntil;
    double distance(){return distance;}
    long lastUpdate(){return lastUpdate;}
    void clear(long now,long pause){anchor=position=processed=null;distance=processedDistance=-1;changedAt=lastUpdate=lastProcess=0;pauseUntil=now+pause;}
    void retry(){processed=null;}
    void observe(Vec3 current,double value,long now){
        if(now<pauseUntil||value<0||value>MetalDetectorSearch.MAX_DISTANCE||!Double.isFinite(value))return;
        if(anchor==null||current.distanceToSqr(anchor)>.0025||distance!=value){anchor=current;changedAt=now;}
        position=current;distance=value;lastUpdate=now;
    }
    Sample take(Vec3 current,long now,boolean retryEmpty){
        if(position==null||now<pauseUntil||now-lastUpdate>FRESH||now-changedAt<STABLE||current.distanceToSqr(position)>.0025)return null;
        boolean same=processed!=null&&current.distanceToSqr(processed)<.0025&&distance==processedDistance;
        if(same&&!retryEmpty||now-lastProcess<STABLE)return null;
        processed=current;processedDistance=distance;lastProcess=now;return new Sample(current,distance);
    }
}
