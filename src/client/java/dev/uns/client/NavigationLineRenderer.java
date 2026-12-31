package dev.uns.client;

import java.util.List;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.world.phys.Vec3;

/** The Rescue Solver's existing 26.3 curved near segment and six-pixel world path. */
final class NavigationLineRenderer {
    static void draw(List<Vec3> path,LocalPlayer player,int color,boolean startFromEye){
        if(path.isEmpty())return;
        int near=0;double distance=Double.MAX_VALUE;
        for(int i=0;i<path.size();i++){double d=path.get(i).distanceToSqr(player.position());if(d<distance){distance=d;near=i;}}
        int end=near;double length=0;
        while(end+1<path.size() && length<8){length+=path.get(end).distanceTo(path.get(end+1));end++;}
        Vec3 goal=path.get(end),tangent=end+1<path.size()?path.get(end+1).subtract(goal).normalize():goal.subtract(path.get(near)).normalize();
        Vec3 eye=player.getEyePosition(),anchor=eye.add(0,startFromEye?0:-1,0).add(goal.subtract(eye).normalize().scale(.7));
        Vec3 control=goal.subtract(tangent.scale(anchor.distanceTo(goal)*.5)),previous=anchor;
        for(int i=1;i<=24;i++){double t=i/24d;Vec3 next=anchor.scale((1-t)*(1-t)).add(control.scale(2*(1-t)*t)).add(goal.scale(t*t));Gizmos.line(previous,next,color,6);previous=next;}
        for(int i=end;i+1<path.size();i++)Gizmos.line(path.get(i),path.get(i+1),color,6);
    }
    private NavigationLineRenderer(){}
}
