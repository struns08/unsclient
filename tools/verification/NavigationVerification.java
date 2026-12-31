package dev.uns.client;

import com.google.gson.*;
import com.mojang.brigadier.CommandDispatcher;
import java.lang.classfile.*;
import java.lang.classfile.instruction.InvokeInstruction;
import java.util.*;
import net.minecraft.world.phys.Vec3;
import net.fabricmc.fabric.api.client.command.v2.*;

/** Tests actual bundled graphs and the port's routing/search, without connecting to Minecraft. */
public final class NavigationVerification {
    private static int checks;
    private static void check(boolean condition,String name){checks++;if(!condition)throw new AssertionError(name);}
    private static void equal(Object actual,Object expected,String name){check(Objects.equals(actual,expected),name+": "+actual+" != "+expected);}
    private static void sharedRenderer(String owner,String method)throws Exception{
        try(var in=NavigationVerification.class.getClassLoader().getResourceAsStream("dev/uns/client/"+owner+".class")){
            var model=ClassFile.of().parse(Objects.requireNonNull(in).readAllBytes());
            check(model.methods().stream().filter(m->m.methodName().stringValue().equals(method)).flatMap(m->m.code().stream()).flatMap(c->c.elementStream())
                .anyMatch(e->e instanceof InvokeInstruction i && i.owner().asInternalName().equals("dev/uns/client/NavigationLineRenderer") && i.name().stringValue().equals("draw")),owner+" uses the same curved renderer");
        }
    }
    public static void main(String[] args)throws Exception{
        var dispatcher=new CommandDispatcher<FabricClientCommandSource>();dispatcher.register(ClientCommands.literal("uns").then(Navigation.command()));
        for(String command:List.of("uns nav","uns nav stop","uns nav list","uns nav list Wizard Tower","uns nav page 123 2","uns nav go 123 5","uns nav Wizard Tower","uns nav 1 70 -2","uns nav ~1 ~ ~-2")){
            var parsed=dispatcher.parse(command,null);check(!parsed.getReader().canRead() && parsed.getExceptions().isEmpty(),"navigation command parses: "+command);
        }
        var graph=NavigationGraph.parse(JsonParser.parseString("""
            {"0":{"Position":"0:70:0","Neighbours":{"1":100,"2":1,"5":5,"6":1,"7":1,"8":1}},
             "1":{"Position":"10:70:0","Name":"Seymour","Tags":["npc"],"Neighbours":{}},
             "2":{"Position":"2:70:0","Neighbours":{"3":1}},
             "3":{"Position":"5:70:0","Neighbours":{"1":1}},
             "4":{"Position":"100:70:0","Name":"Unreachable","Tags":["npc"],"Neighbours":{}},
             "5":{"Position":"20:70:0","Name":"Seymour","Tags":["npc"],"Neighbours":{"1":1}},
             "6":{"Position":"0:70:1","Name":"Portal","Tags":["jump_pad"],"Neighbours":{}},
             "7":{"Position":"0:70:2","Name":"Village","Tags":["area"],"Neighbours":{}},
             "8":{"Position":"0:70:3","Name":"no_area","Tags":["area"],"Neighbours":{}}}
            """).getAsJsonObject());
        Vec3 origin=new Vec3(0,70,0);
        var matches=graph.search(origin,"sEyM","");equal(matches.size(),1,"same-name destinations deduplicate");
        equal(matches.getFirst().node().id(),"1","nearest reachable duplicate selected by route cost");
        equal(matches.getFirst().distance(),3d,"weighted Dijkstra finds the cheaper multi-edge path");
        var all=graph.search(origin,"","Village");equal(all.size(),1,"current area, no_area, internal routes and unreachable nodes are excluded");
        check(graph.names("").contains("Seymour") && !graph.names("").contains("Portal"),"tab completion uses allowed named destinations");
        var route=graph.route(origin,matches.getFirst().node(),null);
        equal(route.points(),List.of(new Vec3(.5,70.5,.5),new Vec3(2.5,70.5,.5),new Vec3(5.5,70.5,.5),new Vec3(10.5,70.5,.5)),"rendered route follows the actual shortest graph path");
        var rerouted=graph.route(new Vec3(20,70,0),matches.getFirst().node(),null);equal(rerouted.target().id(),"5","moving closer to another same-name target reroutes automatically");
        equal(graph.route(origin,graph.nodes.get("4"),null),null,"unreachable target does not get a fake direct line");
        var coordinateRoute=graph.route(origin,null,new Vec3(11,70,0));equal(coordinateRoute.points().getLast(),new Vec3(11.5,70.5,.5),"coordinate route includes the requested final point");
        equal(NavigationGraph.coordinates("~1 ~ ~-2",new Vec3(10,80,20)),new Vec3(11,80,18),"relative coordinates");
        equal(NavigationGraph.coordinates("1.5 70 -2.5",origin),new Vec3(1.5,70,-2.5),"decimal coordinates");
        for(String invalid:List.of("NaN 0 0","Infinity 0 0","30000001 0 0","1 2","not coordinates"))equal(NavigationGraph.coordinates(invalid,origin),null,"invalid goal rejected: "+invalid);
        equal(NavigationGraph.islandKey("SPIDERS_DEN",""),"SPIDER_DEN","Spider's Den API alias");
        equal(NavigationGraph.islandKey("THE_BARN",""),"THE_FARMING_ISLANDS","Farming Islands API alias");
        equal(NavigationGraph.islandKey("JERRYS_WORKSHOP",""),"WINTER","winter island API alias");
        equal(NavigationGraph.islandKey("DWARVEN_MINES","Dwarven Base Camp"),"GLACITE_TUNNELS","Glacite graph uses scoreboard area");
        equal(NavigationGraph.islandKey("DWARVEN_MINES","The Forge"),"DWARVEN_MINES","normal Mines graph remains selected");
        int points=0,destinations=0;
        for(String island:NavigationGraph.ISLANDS){
            var bundled=NavigationGraph.load(island);check(!bundled.nodes.isEmpty(),island+" graph loads");points+=bundled.nodes.size();
            for(var node:bundled.nodes.values()){
                check(NavigationGraph.finite(node.position()),island+" finite point "+node.id());
                for(var edge:node.edges().entrySet())check(bundled.nodes.containsKey(edge.getKey()) && Double.isFinite(edge.getValue()) && edge.getValue()>=0,island+" valid directed edge");
            }
            var target=bundled.nodes.values().stream().filter(NavigationGraph.Node::destination).findFirst().orElse(null);
            if(target!=null){destinations+=bundled.names("").size();check(bundled.route(target.position(),target,null)!=null,island+" named goal can be routed");}
        }
        check(destinations>100,"full destination catalog is bundled");
        sharedRenderer("Navigation","render");sharedRenderer("RescueSolver","renderNavigation");
        System.out.println("Navigation: "+checks+" checks passed across "+NavigationGraph.ISLANDS.size()+" island graphs, "+points+" points and "+destinations+" unique destinations.");
    }
}
