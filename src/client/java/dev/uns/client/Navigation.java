package dev.uns.client;

import com.mojang.brigadier.arguments.*;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import java.util.*;
import java.util.concurrent.*;
import net.fabricmc.fabric.api.client.command.v2.*;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelExtractionEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.gizmos.*;
import net.minecraft.network.chat.*;
import net.minecraft.world.phys.*;
import tech.thatgravyboat.skyblockapi.api.location.LocationAPI;
import tech.thatgravyboat.skyblockapi.api.profile.profile.ProfileAPI;

/** Adaptation of SkyHanni NavigationHelper/IslandGraphs (LGPL-2.1).
 * Client-side route guidance only; never moves the player or sends a server command. */
final class Navigation {
    static final int MODULE=103;
    private static final int PAGE_SIZE=10;
    private static final ExecutorService WORKER=Executors.newSingleThreadExecutor(r->{var thread=new Thread(r,"UNS navigation");thread.setDaemon(true);return thread;});
    private static final Map<String,CompletableFuture<NavigationGraph>> GRAPHS=new ConcurrentHashMap<>();
    private record Context(Object world,UUID profile,String island){}
    private static volatile long epoch;
    private static long searchToken,nextTick,nextRoute,nextWarm;
    private static Context searchContext,activeContext;
    private static NavigationGraph activeGraph;
    private static NavigationGraph.Node requested;
    private static Vec3 coordinates,target,lastPosition;
    private static String label="",lastQuery="";
    private static List<NavigationGraph.Match> results=List.of();
    private static List<Vec3> path=List.of();
    private static boolean routePending;
    private static double remaining,totalDistance;

    static boolean enabled(){return UnsClient.STATS.flag("navigation",true);}
    static boolean active(){return activeContext!=null;}
    static String destination(){return active()?label:"No active route";}
    static void init(){
        ClientTickEvents.END_CLIENT_TICK.register(Navigation::tick);
        LevelExtractionEvents.END_EXTRACTION.register(context->render());
        ClientCommandRegistrationCallback.EVENT.register((dispatcher,access)->dispatcher.register(command("unsnav")));
    }
    static LiteralArgumentBuilder<FabricClientCommandSource> command(){return command("nav");}
    private static LiteralArgumentBuilder<FabricClientCommandSource> command(String name){
        return ClientCommands.literal(name).executes(context->search("",true))
            .then(ClientCommands.literal("stop").executes(context->stop(true)))
            .then(ClientCommands.literal("list").executes(context->search(lastQuery,false))
                .then(ClientCommands.argument("search",StringArgumentType.greedyString()).executes(context->search(StringArgumentType.getString(context,"search"),false))))
            .then(ClientCommands.literal("page")
                .then(ClientCommands.argument("token",LongArgumentType.longArg(1))
                    .then(ClientCommands.argument("page",IntegerArgumentType.integer(1)).executes(context->showPage(LongArgumentType.getLong(context,"token"),IntegerArgumentType.getInteger(context,"page"))))))
            .then(ClientCommands.literal("go")
                .then(ClientCommands.argument("token",LongArgumentType.longArg(1))
                    .then(ClientCommands.argument("id",StringArgumentType.word()).executes(context->select(LongArgumentType.getLong(context,"token"),StringArgumentType.getString(context,"id"))))))
            .then(ClientCommands.argument("destination",StringArgumentType.greedyString())
                .suggests((context,builder)->{
                    var here=context();var graph=here==null?null:cached(here.island);
                    return SharedSuggestionProvider.suggest(graph==null?List.<String>of():graph.names(SkyblockContext.area(Minecraft.getInstance())),builder);
                })
                .executes(context->{String text=StringArgumentType.getString(context,"destination");var mc=Minecraft.getInstance();
                    Vec3 goal=mc.player==null?null:NavigationGraph.coordinates(text,mc.player.position());
                    return goal==null?search(text,true):custom(goal);
                }));
    }
    private static Context context(){
        var mc=Minecraft.getInstance();if(mc.player==null || !SkyblockContext.onSkyblock(mc))return null;
        var island=LocationAPI.INSTANCE.getIsland();if(island==null)return null;
        String key=NavigationGraph.islandKey(island.name(),island.name().equals("DWARVEN_MINES")?SkyblockContext.area(mc):"");
        return new Context(mc.level,ProfileAPI.INSTANCE.getProfileUuid(),key);
    }
    private static boolean valid(Context expected,long token){return token==epoch && enabled() && Objects.equals(expected,context());}
    private static CompletableFuture<NavigationGraph> load(String key){return GRAPHS.computeIfAbsent(key,k->CompletableFuture.supplyAsync(()->NavigationGraph.load(k),WORKER));}
    private static NavigationGraph cached(String key){var future=GRAPHS.get(key);return future==null || !future.isDone() || future.isCompletedExceptionally()?null:future.getNow(null);}
    private static void say(String text){send(ChatMessages.message(text));}
    private static void send(Component message){var mc=Minecraft.getInstance();if(mc.player!=null)mc.gui.hud.getChat().addClientSystemMessage(message);}
    private static MutableComponent button(String text,String command,String hover,int color){
        return Component.literal(text).withStyle(style->style.withColor(color).withBold(false).withClickEvent(new ClickEvent.RunCommand(command)).withHoverEvent(new HoverEvent.ShowText(Component.literal(hover))));
    }
    private static boolean ready(Context here){
        if(!enabled()){say("Navigation is disabled. Enable it under General modules.");return false;}
        if(here==null){say("Join SkyBlock to use /uns nav.");return false;}
        if(!NavigationGraph.ISLANDS.contains(here.island)){say("No bundled navigation map is available for this island.");return false;}
        return true;
    }
    private static int search(String input,boolean instant){
        var here=context();if(!ready(here))return 1;
        stop(false);lastQuery=input.replaceAll("§.","").strip();String query=lastQuery;
        long token=++epoch;searchContext=here;searchToken=token;results=List.of();
        var mc=Minecraft.getInstance();Vec3 origin=mc.player.position();String area=SkyblockContext.area(mc);
        say("Finding navigation locations"+(query.isBlank()?"...":" matching \""+query+"\"..."));
        load(here.island).thenApplyAsync(graph->{if(epoch!=token)throw new CancellationException();return graph.search(origin,query,area);},WORKER)
            .whenComplete((matches,error)->mc.execute(()->{
                if(!valid(here,token))return;
                if(error!=null){say("Navigation map could not be loaded. Check the client log.");org.slf4j.LoggerFactory.getLogger("Uns").warn("Navigation search failed for "+here.island,error);return;}
                results=matches;
                if(instant && !query.isBlank() && UnsClient.STATS.flag("navigationInstant",true)){
                    var exact=matches.stream().filter(m->m.node().cleanName().equalsIgnoreCase(query)).findFirst();
                    var chosen=exact.orElse(matches.size()==1?matches.getFirst():null);
                    if(chosen!=null){start(here,cached(here.island),chosen.node(),null);return;}
                }
                showPage(token,1);
            }));return 1;
    }
    private static int showPage(long token,int page){
        if(token!=searchToken || !valid(searchContext,token)){say("That navigation list expired. Run /uns nav again.");return 1;}
        if(results.isEmpty()){say("No reachable locations found"+(lastQuery.isBlank()?".":" matching \""+lastQuery+"\"."));return 1;}
        int pages=(results.size()+PAGE_SIZE-1)/PAGE_SIZE;page=Math.clamp(page,1,pages);
        say("Navigation locations"+(lastQuery.isBlank()?"":" matching \""+lastQuery+"\"")+" — "+page+"/"+pages);
        for(int i=(page-1)*PAGE_SIZE;i<Math.min(results.size(),page*PAGE_SIZE);i++){
            var match=results.get(i);var node=match.node();String type=NavigationGraph.TYPES.get(node.type());
            var line=ChatMessages.prefix().append(button(node.cleanName()+" ("+type+")", "/uns nav go "+token+" "+node.id(),
                "Name: "+node.cleanName()+"\nType: "+type+"\nRoute distance: "+distance(match.distance())+"\nClick to navigate",tagColor(node.type())))
                .append(Component.literal(" "+distance(match.distance())).withColor(0xffff55));
            send(line);
        }
        var footer=ChatMessages.prefix();
        if(page>1)footer.append(button("[Previous] ","/uns nav page "+token+" "+(page-1),"Previous locations",0x55ffff));
        if(page<pages)footer.append(button("[Next] ","/uns nav page "+token+" "+(page+1),"More locations",0x55ffff));
        footer.append(button("[Stop]","/uns nav stop","Stop navigating",0xff5555));send(footer);return 1;
    }
    private static int select(long token,String id){
        if(token!=searchToken || !valid(searchContext,token)){say("That navigation list expired. Run /uns nav again.");return 1;}
        var chosen=results.stream().filter(m->m.node().id().equals(id)).findFirst();
        if(chosen.isEmpty()){say("That destination is not in the current navigation results.");return 1;}
        start(searchContext,cached(searchContext.island),chosen.get().node(),null);return 1;
    }
    private static int custom(Vec3 goal){
        var here=context();if(!ready(here))return 1;stop(false);long token=++epoch;var mc=Minecraft.getInstance();
        say("Preparing navigation to "+coordinateLabel(goal)+"...");
        load(here.island).whenComplete((graph,error)->mc.execute(()->{
            if(!valid(here,token))return;if(error!=null){say("Navigation map could not be loaded.");return;}start(here,graph,null,goal);
        }));return 1;
    }
    private static void start(Context here,NavigationGraph graph,NavigationGraph.Node node,Vec3 goal){
        if(graph==null)return;stop(false);activeContext=here;activeGraph=graph;requested=node;coordinates=goal;
        target=node==null?goal:node.position();label=node==null?"Custom goal ("+coordinateLabel(goal)+")":node.cleanName();
        send(ChatMessages.message("Navigating to "+label+". ").append(button("[Stop] ","/uns nav stop","Stop navigating",0xff5555))
            .append(button("[Back to results]","/uns nav list","Stop and return to the last search",0x55ffff)));
        updateRoute(Minecraft.getInstance());
    }
    static int stop(boolean feedback){
        boolean had=active() || searchContext!=null;++epoch;activeContext=null;activeGraph=null;requested=null;coordinates=target=lastPosition=null;
        path=List.of();routePending=false;nextRoute=0;remaining=totalDistance=0;searchContext=null;results=List.of();searchToken=0;
        if(feedback)say(had?"Navigation stopped.":"No navigation is currently active.");return 1;
    }
    private static void tick(Minecraft mc){
        long now=System.currentTimeMillis();
        if(enabled() && mc.player!=null && now>=nextWarm){nextWarm=now+5000;var here=context();if(here!=null && NavigationGraph.ISLANDS.contains(here.island))load(here.island);}
        if(!active() && searchContext==null)return;
        if(!enabled() || mc.player==null || mc.level!=(active()?activeContext:searchContext).world){boolean wasActive=active();stop(false);if(wasActive)say("Navigation stopped because the world changed or navigation was disabled.");return;}
        if(now<nextTick)return;nextTick=now+250;
        if(!Objects.equals(active()?activeContext:searchContext,context())){boolean wasActive=active();stop(false);if(wasActive)say("Navigation stopped because the island or profile changed.");return;}
        if(!active())return;
        if(mc.player.position().distanceToSqr(target)<9){String name=label;stop(false);say("Navigation reached "+name+"!");return;}
        if(now>=nextRoute && !routePending && (lastPosition==null || lastPosition.distanceToSqr(mc.player.position())>.25))updateRoute(mc);
    }
    private static void updateRoute(Minecraft mc){
        if(mc.player==null || activeGraph==null)return;
        routePending=true;nextRoute=System.currentTimeMillis()+500;lastPosition=mc.player.position();
        long token=epoch;var here=activeContext;var graph=activeGraph;var node=requested;var goal=coordinates;Vec3 origin=lastPosition;
        CompletableFuture.supplyAsync(()->{if(epoch!=token)throw new CancellationException();return graph.route(origin,node,goal);},WORKER)
            .whenComplete((route,error)->mc.execute(()->{
                if(!valid(here,token))return;routePending=false;
                if(error!=null || route==null){stop(false);say("No mapped route reaches that destination from here.");return;}
                path=route.points();remaining=route.distance();totalDistance=Math.max(totalDistance,remaining);
                if(node!=null)target=route.target().position();
            }));
    }
    private static int tagColor(String tag){return switch(tag){case "npc"->0xffff55;case "area","grind_crops"->0x00aa00;case "small_area"->0x55ff55;case "slayer","grind_mobs","crimson_miniboss"->0xff5555;case "grind_ores"->0x00aaaa;default->0xffffff;};}
    private static String distance(double value){return String.format(Locale.ROOT,"%.1fm",value);}
    private static String coordinateLabel(Vec3 point){return String.format(Locale.ROOT,"%.1f %.1f %.1f",point.x,point.y,point.z);}
    private static void render(){
        var mc=Minecraft.getInstance();if(!active() || !enabled() || mc.player==null || mc.level!=activeContext.world || mc.gui.hud.isHidden())return;
        int color=VisualFeatures.color(UnsClient.STATS.option("navigationColor",7,VisualFeatures.PALETTE.length));
        NavigationLineRenderer.draw(path,mc.player,color,UnsClient.STATS.flag("navigationStartEye",false));
        if(UnsClient.STATS.flag("navigationMarker",true))Gizmos.cuboid(new AABB(target,target.add(1,1,1)),GizmoStyle.fill((color&0xffffff)|0x60000000)).setAlwaysOnTop();
        String caption=label;
        if(!path.isEmpty() && UnsClient.STATS.flag("navigationDistance",true))caption+=" · "+distance(remaining)+(totalDistance>0?" · "+Math.clamp(Math.round((1-remaining/totalDistance)*100),0,100)+"%":"");
        Gizmos.billboardText(caption,target.add(.5,1.7,.5),TextGizmo.Style.forColorAndCentered(color).withScale(.8f)).setAlwaysOnTop();
    }
    private Navigation(){}
}
