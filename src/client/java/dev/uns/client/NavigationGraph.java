package dev.uns.client;

import com.google.gson.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import net.minecraft.world.phys.Vec3;

/** Java port of SkyHanni's Graph/NavigationHelper destination filtering and Dijkstra routing.
 * SkyHanni contributors, LGPL-2.1; bundled graph data is SkyHanni-REPO MIT data. */
final class NavigationGraph {
    static final Set<String> ISLANDS=Set.of("BACKWATER_BAYOU","CRIMSON_ISLE","CRYSTAL_HOLLOWS","DEEP_CAVERNS","DUNGEON_HUB",
        "DWARVEN_MINES","GALATEA","GLACITE_TUNNELS","GOLD_MINES","HUB","LOTUS_ATOLL","MAIN_LOBBY","SAFARI","SPIDER_DEN",
        "THE_END","THE_FARMING_ISLANDS","THE_PARK","THE_RIFT","TORRHUS_CANYON","WINTER");
    static final Map<String,String> TYPES=Map.of("npc","NPC","area","Area","small_area","Small Area","poi","Point of Interest",
        "slayer","Slayer","grind_mobs","Mob Spawn Area","grind_ores","Ore Vein","grind_crops","Crop Area","crimson_miniboss","Crimson Miniboss");
    record Node(String id,Vec3 position,String name,List<String> tags,Map<String,Double> edges){
        String type(){return tags.stream().filter(TYPES::containsKey).findFirst().orElse("");}
        String cleanName(){return name.replaceAll("§.","");}
        boolean destination(){return !cleanName().isBlank() && !cleanName().equalsIgnoreCase("none") && !cleanName().equalsIgnoreCase("no_area") && !type().isEmpty();}
        boolean sameDestination(Node other){return cleanName().equalsIgnoreCase(other.cleanName()) && new HashSet<>(tags.stream().filter(TYPES::containsKey).toList()).equals(new HashSet<>(other.tags.stream().filter(TYPES::containsKey).toList()));}
    }
    record Match(Node node,double distance){}
    record Route(Node target,List<Vec3> points,double distance){}
    private record Visit(String id,double cost){}
    private record Tree(String origin,Map<String,Double> costs,Map<String,String> previous){}
    final Map<String,Node> nodes;
    private NavigationGraph(Map<String,Node> nodes){this.nodes=Collections.unmodifiableMap(new LinkedHashMap<>(nodes));}
    static String islandKey(String island,String area){
        String key=switch(island){case "SPIDERS_DEN"->"SPIDER_DEN";case "THE_BARN"->"THE_FARMING_ISLANDS";case "JERRYS_WORKSHOP"->"WINTER";default->island;};
        return key.equals("DWARVEN_MINES") && Set.of("Glacite Tunnels","Dwarven Base Camp","Great Glacite Lake","Fossil Research Center").contains(area)?"GLACITE_TUNNELS":key;
    }
    static NavigationGraph load(String island){
        if(!ISLANDS.contains(island))throw new IllegalArgumentException("No navigation graph for this island.");
        try(var stream=NavigationGraph.class.getResourceAsStream("/assets/uns/navigation/"+island+".json")){
            if(stream==null)throw new IOException("Missing island graph: "+island);
            try(var reader=new InputStreamReader(stream,StandardCharsets.UTF_8)){return parse(JsonParser.parseReader(reader).getAsJsonObject());}
        }catch(IOException error){throw new IllegalStateException("Navigation route data is unavailable.",error);}
    }
    static NavigationGraph parse(JsonObject data){
        var nodes=new LinkedHashMap<String,Node>();
        for(var entry:data.entrySet()){
            if(!entry.getKey().matches("\\d+"))continue;
            var value=entry.getValue().getAsJsonObject();var coordinates=value.get("Position").getAsString().split(":");
            if(coordinates.length!=3)throw new IllegalArgumentException("Invalid navigation point");
            var position=new Vec3(Double.parseDouble(coordinates[0]),Double.parseDouble(coordinates[1]),Double.parseDouble(coordinates[2]));
            if(!finite(position))throw new IllegalArgumentException("Non-finite navigation point");
            var tags=new ArrayList<String>();if(value.has("Tags"))value.getAsJsonArray("Tags").forEach(tag->tags.add(tag.getAsString()));
            var edges=new LinkedHashMap<String,Double>();
            if(value.has("Neighbours"))for(var edge:value.getAsJsonObject("Neighbours").entrySet()){
                double weight=edge.getValue().getAsDouble();if(!Double.isFinite(weight) || weight<0)throw new IllegalArgumentException("Invalid navigation edge");
                edges.put(edge.getKey(),weight);
            }
            nodes.put(entry.getKey(),new Node(entry.getKey(),position,value.has("Name")?value.get("Name").getAsString():"",List.copyOf(tags),Map.copyOf(edges)));
        }
        for(var node:nodes.values())for(String id:node.edges.keySet())if(!nodes.containsKey(id))throw new IllegalArgumentException("Missing navigation neighbor "+id);
        return new NavigationGraph(nodes);
    }
    static boolean finite(Vec3 point){return Double.isFinite(point.x) && Double.isFinite(point.y) && Double.isFinite(point.z);}
    static Vec3 coordinates(String text,Vec3 origin){
        var parts=text.strip().split("\\s+");if(parts.length!=3)return null;
        try{
            double[] values=new double[3],base={origin.x,origin.y,origin.z};
            for(int i=0;i<3;i++){
                String part=parts[i];values[i]=part.startsWith("~")?base[i]+(part.length()==1?0:Double.parseDouble(part.substring(1))):Double.parseDouble(part);
                if(!Double.isFinite(values[i]) || Math.abs(values[i])>30_000_000)return null;
            }
            return new Vec3(values[0],values[1],values[2]);
        }catch(NumberFormatException invalid){return null;}
    }
    Node nearest(Vec3 position){return nodes.values().stream().min(Comparator.comparingDouble(n->n.position.distanceToSqr(position))).orElse(null);}
    private Tree distances(Vec3 origin){
        var first=nearest(origin);if(first==null)return new Tree("",Map.of(),Map.of());
        var costs=new HashMap<String,Double>();var previous=new HashMap<String,String>();
        var queue=new PriorityQueue<Visit>(Comparator.comparingDouble(Visit::cost));costs.put(first.id,0d);queue.add(new Visit(first.id,0));
        while(!queue.isEmpty()){
            if(Thread.currentThread().isInterrupted())throw new java.util.concurrent.CancellationException();
            var current=queue.remove();if(current.cost>costs.getOrDefault(current.id,Double.POSITIVE_INFINITY))continue;
            for(var edge:nodes.get(current.id).edges.entrySet()){
                double cost=current.cost+edge.getValue();if(cost>=costs.getOrDefault(edge.getKey(),Double.POSITIVE_INFINITY))continue;
                costs.put(edge.getKey(),cost);previous.put(edge.getKey(),current.id);queue.add(new Visit(edge.getKey(),cost));
            }
        }
        return new Tree(first.id,Map.copyOf(costs),Map.copyOf(previous));
    }
    List<Match> search(Vec3 origin,String search,String currentArea){
        var tree=distances(origin);String query=search.strip().toLowerCase(Locale.ROOT);var matches=new ArrayList<Match>();
        for(var node:nodes.values()){
            if(!node.destination() || node.cleanName().equalsIgnoreCase(currentArea) || !node.cleanName().toLowerCase(Locale.ROOT).contains(query))continue;
            Double distance=tree.costs.get(node.id);if(distance!=null)matches.add(new Match(node,distance));
        }
        matches.sort(Comparator.comparingDouble(Match::distance).thenComparing(m->m.node.cleanName(),String.CASE_INSENSITIVE_ORDER));
        var unique=new LinkedHashMap<String,Match>();for(var match:matches)unique.putIfAbsent(match.node.cleanName().toLowerCase(Locale.ROOT)+"|"+match.node.type(),match);
        return List.copyOf(unique.values());
    }
    List<String> names(String currentArea){return nodes.values().stream().filter(Node::destination).map(Node::cleanName).filter(n->!n.equalsIgnoreCase(currentArea)).distinct().sorted(String.CASE_INSENSITIVE_ORDER).toList();}
    Route route(Vec3 origin,Node requested,Vec3 coordinates){
        var tree=distances(origin);Node target;
        if(requested!=null)target=nodes.values().stream().filter(n->n.sameDestination(requested) && tree.costs.containsKey(n.id))
            .min(Comparator.comparingDouble(n->tree.costs.get(n.id))).orElse(null);
        else target=nearest(coordinates);
        if(target==null || !tree.costs.containsKey(target.id))return null;
        var reversed=new ArrayList<Vec3>();String at=target.id;
        while(at!=null){reversed.add(nodes.get(at).position.add(.5,.5,.5));if(at.equals(tree.origin))break;at=tree.previous.get(at);}
        if(at==null)return null;Collections.reverse(reversed);
        Vec3 goal=requested==null?coordinates:target.position,center=goal.add(.5,.5,.5);
        if(reversed.getLast().distanceToSqr(center)>1e-8)reversed.add(center);
        double distance=tree.costs.get(target.id)+origin.distanceTo(nodes.get(tree.origin).position)+(requested==null?target.position.distanceTo(goal):0);
        return new Route(target,List.copyOf(reversed),distance);
    }
}
