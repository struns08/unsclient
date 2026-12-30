package dev.uns.client;

import com.google.gson.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import net.minecraft.world.phys.Vec3;

/** Route data: SkyHanni-REPO (MIT). Parkour progression adapted from SkyHanni
 * RescueMissionWaypoints/ParkourHelper (LGPL-2.1); see THIRD_PARTY_NOTICES.md. */
final class RescueRoutes {
    record Node(Vec3 position,String name,Map<String,Double> neighbours,double extraWeight) {}
    record Visit(String id,double cost) {}
    final Map<String,Map<String,List<Vec3>>> routes;
    final Map<String,Node> graph;
    private static final List<Vec3> UNSAFE=List.of(new Vec3(6.9,105,-852),new Vec3(-9.2,114.1,-882.1),new Vec3(-30.9,114,-884.1),new Vec3(-37.4,114.1,-888.5));

    RescueRoutes() {
        Map<String,Map<String,List<Vec3>>> loaded=new HashMap<>();
        json("rescue-routes.json").entrySet().forEach(faction->{
            Map<String,List<Vec3>> tiers=new HashMap<>();
            faction.getValue().getAsJsonObject().entrySet().forEach(tier->{
                List<Vec3> points=new ArrayList<>();tier.getValue().getAsJsonArray().forEach(p->points.add(point(p.getAsString())));
                tiers.put(tier.getKey(),List.copyOf(points));
            });loaded.put(faction.getKey(),Map.copyOf(tiers));
        });routes=Map.copyOf(loaded);
        Map<String,Node> nodes=new HashMap<>();
        json("rescue-crimson-graph.json").entrySet().forEach(entry->{
            var object=entry.getValue().getAsJsonObject();Map<String,Double> edges=new HashMap<>();
            if(object.has("Neighbours")) object.getAsJsonObject("Neighbours").entrySet().forEach(e->{double weight=e.getValue().getAsDouble();if(Double.isFinite(weight) && weight>=0) edges.put(e.getKey(),weight);});
            nodes.put(entry.getKey(),new Node(point(object.get("Position").getAsString()),object.has("Name")?object.get("Name").getAsString():"",Map.copyOf(edges),object.has("ExtraWeight")?object.get("ExtraWeight").getAsDouble():0));
        });graph=Map.copyOf(nodes);
    }
    private static JsonObject json(String file) {
        try(var stream=RescueRoutes.class.getResourceAsStream("/assets/uns/"+file)) {
            if(stream==null) throw new IOException("Missing bundled "+file);
            return JsonParser.parseReader(new InputStreamReader(stream,StandardCharsets.UTF_8)).getAsJsonObject();
        } catch(IOException e) {throw new IllegalStateException("Cannot load Rescue routes",e);}
    }
    private static Vec3 point(String value) {var a=value.split(":");if(a.length!=3) throw new IllegalArgumentException(value);return new Vec3(Double.parseDouble(a[0]),Double.parseDouble(a[1]),Double.parseDouble(a[2]));}
    List<Vec3> route(String faction,String tier,int variant) {return routes.getOrDefault(faction,Map.of()).getOrDefault(tier.equals("S")?"S"+variant:tier,List.of());}
    Vec3 named(String name) {return graph.values().stream().filter(n->n.name.equals(name)).map(Node::position).findFirst().orElse(null);}
    static boolean unsafe(Vec3 p) {return UNSAFE.stream().anyMatch(v->v.distanceToSqr(p)<9);}
    private String nearest(Vec3 point,boolean avoidGuards) {return graph.entrySet().stream().filter(e->!avoidGuards || !unsafe(e.getValue().position)).min(Comparator.comparingDouble(e->e.getValue().position.distanceToSqr(point))).map(Map.Entry::getKey).orElse(null);}
    List<Vec3> path(Vec3 start,Vec3 end,boolean avoidGuards) {
        String first=nearest(start,avoidGuards),last=nearest(end,avoidGuards);if(first==null || last==null) return List.of();
        Map<String,Double> costs=new HashMap<>();Map<String,String> previous=new HashMap<>();
        PriorityQueue<Visit> queue=new PriorityQueue<>(Comparator.comparingDouble(Visit::cost));costs.put(first,0d);queue.add(new Visit(first,0));
        while(!queue.isEmpty()) {
            var current=queue.remove();if(current.cost>costs.getOrDefault(current.id,Double.POSITIVE_INFINITY)) continue;
            if(current.id.equals(last)) break;
            for(var edge:graph.get(current.id).neighbours.entrySet()) {
                Node next=graph.get(edge.getKey());if(next==null || (avoidGuards && unsafe(next.position))) continue;
                double cost=current.cost+edge.getValue()+Math.max(0,next.extraWeight);
                if(cost>=costs.getOrDefault(edge.getKey(),Double.POSITIVE_INFINITY)) continue;
                costs.put(edge.getKey(),cost);previous.put(edge.getKey(),current.id);queue.add(new Visit(edge.getKey(),cost));
            }
        }
        if(!costs.containsKey(last)) return List.of();
        List<Vec3> result=new ArrayList<>();for(String at=last;at!=null;at=previous.get(at)) result.add(graph.get(at).position.add(.5,.5,.5));
        Collections.reverse(result);result.add(end.add(.5,.5,.5));return List.copyOf(result);
    }
    static String tier(String name) {
        String clean=name.replaceAll("§.","").strip();
        if(!clean.matches("[ⓈⒶⒷⒸⒹ] Rescue Mission")) return null;
        return switch(clean.charAt(0)) {case 'Ⓢ'->"S";case 'Ⓐ'->"A";case 'Ⓑ'->"B";case 'Ⓒ'->"C";default->"D";};
    }
    static Vec3 center(Vec3 p) {return p.add(.5,1,.5);}
    static final class Progress {
        final List<Vec3> points;int current=-1;boolean visible;
        Progress(List<Vec3> points) {this.points=List.copyOf(points);}
        void reset() {current=-1;visible=false;}
        boolean update(Vec3 player,boolean onGround) {
            if(points.isEmpty()) return false;
            if(current==points.size()-1) visible=false;
            if(visible && onGround) for(int i=0;i<points.size();i++) if(center(points.get(i)).distanceTo(player)<3.5) current=i;
            double distance=center(points.getFirst()).distanceTo(player);
            if(distance<3.5) visible=true;else if(distance>15 && current<1) visible=false;
            return visible && current==points.size()-1;
        }
        Vec3 preview(Vec3 player,int lookAhead) {
            if(current<0 || current+lookAhead>=points.size()) return null;
            Vec3 a=center(points.get(current)),b=center(points.get(current+1));double length=a.distanceTo(b);
            if(length==0 || player.distanceTo(b)>length) return null;
            return points.get(current+lookAhead-1).lerp(points.get(current+lookAhead),player.distanceTo(a)/length);
        }
    }
}
