package dev.uns.client;

import java.awt.Color;
import java.util.*;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelExtractionEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.gizmos.*;
import net.minecraft.network.chat.*;
import net.minecraft.world.phys.*;
import tech.thatgravyboat.skyblockapi.api.location.LocationAPI;
import tech.thatgravyboat.skyblockapi.api.profile.profile.ProfileAPI;
import tech.thatgravyboat.skyblockapi.api.profile.reputation.ReputationAPI;

/** Minecraft 26.3 port of SkyHanni RescueMissionWaypoints and ParkourHelper.
 * Original authors: SkyHanni contributors. LGPL-2.1; see bundled license/notices.
 * No automatic movement or interactions: only the original mission waypoints. */
final class RescueSolver {
    static final int MODULE=100;
    private static RescueRoutes data;
    private static boolean dataFailed,tierWasUnknown;
    private static Object world;
    private static UUID profile;
    private static String tier,factionAtStart;
    private static RescueRoutes.Progress parkour;
    private static Vec3 target,lastPathPosition;
    private static String targetLabel="",targetKind="";
    private static int targetColor,variantAtStart;
    private static long nextPath;
    private static List<Vec3> path=List.of();

    static boolean enabled() {return UnsClient.STATS.flag("rescueSolver",false);}
    private static boolean crimson() {var island=LocationAPI.INSTANCE.getIsland();return island!=null && island.name().equals("CRIMSON_ISLE");}
    private static boolean agentPath() {return UnsClient.STATS.flag("rescueAgentPath",true);}
    private static boolean hostagePath() {return UnsClient.STATS.flag("rescueHostagePath",true);}
    private static String faction() {
        int override=UnsClient.STATS.option("rescueFaction",0,3);if(override!=0) return override==1?"Barbarian":"Mage";
        var current=ReputationAPI.INSTANCE.getCurrentFaction();return current==null?null:current.name().equals("MAGE")?"Mage":"Barbarian";
    }
    private static boolean load() {
        if(data!=null) return true;if(dataFailed) return false;
        try {data=new RescueRoutes();return true;}
        catch(RuntimeException e) {dataFailed=true;org.slf4j.LoggerFactory.getLogger("Uns").error("Cannot load bundled Rescue mission data",e);say("Rescue route data could not be loaded.");return false;}
    }
    static void init() {
        ClientTickEvents.END_CLIENT_TICK.register(RescueSolver::tick);
        LevelExtractionEvents.END_EXTRACTION.register(context->render());
        ClientCommandRegistrationCallback.EVENT.register((dispatcher,access)->dispatcher.register(ClientCommands.literal("unsrescue")
            .then(ClientCommands.literal("retry").executes(context->{if(enabled() && crimson()) navigateBoard("try again");return 1;}))));
    }
    static void reset() {parkour=null;tier=null;tierWasUnknown=false;clearNavigation();}
    static void resetProgress() {if(parkour!=null) {parkour.reset();navigateStart();}}
    private static void stop() {parkour=null;clearNavigation();}
    private static void clearNavigation() {target=null;path=List.of();lastPathPosition=null;targetKind="";}
    private static void tick(Minecraft mc) {
        UUID current=mc.player==null?null:ProfileAPI.INSTANCE.getProfileUuid();
        if(!Objects.equals(current,profile)) {reset();profile=current;}
        if(world!=mc.level) {stop();world=mc.level;}
        if(!enabled() || mc.player==null || !crimson()) {stop();return;}
        if(mc.gui.screen() instanceof AbstractContainerScreen<?> menu && menu.getTitle().getString().equals("Rescue") && menu.getMenu().slots.size()>22) {
            String found=RescueRoutes.tier(menu.getMenu().slots.get(22).getItem().getHoverName().getString());
            if(found!=null && !found.equals(tier)) {tier=found;if(tierWasUnknown) {tierWasUnknown=false;say("Now the tier is known!");navigateAgent();}}
        }
        if(parkour!=null && (!hostagePath() || !Objects.equals(factionAtStart,faction()))) stop();
        if(parkour!=null && variantAtStart!=UnsClient.STATS.option("rescueVariant",0,2)) start();
        if(target==null) return;
        if((targetKind.equals("agent") && !agentPath()) || (targetKind.equals("start") && parkour==null) || (targetKind.equals("board") && !agentPath() && !hostagePath())) {clearNavigation();return;}
        if(mc.player.position().distanceToSqr(target)<9) {clearNavigation();return;}
        long now=System.currentTimeMillis();
        if(now>=nextPath && (lastPathPosition==null || lastPathPosition.distanceToSqr(mc.player.position())>4)) {
            nextPath=now+1000;lastPathPosition=mc.player.position();
            path=data.path(lastPathPosition,target,parkour!=null);
        }
    }
    private static void say(String message) {var player=Minecraft.getInstance().player;if(player!=null) player.sendSystemMessage(ChatMessages.message(message));}
    static void chat(String text) {
        if(!enabled() || !crimson() || ActualGameChat.isPlayerMessage(text)) return;
        String clean=text.replaceAll("§.","").strip();
        if(hostagePath()) {
            if(clean.equals("[NPC] Undercover Agent: Here's what you need to do.")) {
                if(tier!=null) start();else {say("Rescue mission tier still not known! Check out the Quest Board first!");navigateBoard("forgot to check out tier");}
            }
            if(clean.equals("[NPC] Rescue Recruiter: You want to help us rescue a hostage from those filthy brutes over there?")) {
                if(tier==null) {say("Rescue mission tier not known! Check out the Quest Board first!");tierWasUnknown=true;return;}
                navigateAgent();
            }
            if(clean.equals("The guards captured you and threw you out.")) resetProgress();
        }
        if(parkour==null) return;
        if(clean.equals("[NPC] Undercover Agent: It's too dangerous for you?") || clean.equals("You left the area and failed your rescue mission.")) {
            stop();if(hostagePath()) {
                var player=Minecraft.getInstance().player;if(player!=null) player.sendSystemMessage(ChatMessages.message("Wanna retry the rescue mission quest? Click here!").withStyle(s->s.withClickEvent(new ClickEvent.RunCommand("/unsrescue retry"))));
            }
        } else if(clean.equals("You took too long and the agents found someone else.")) {stop();if(hostagePath()) navigateBoard("run out of time");}
    }
    private static void start() {
        stop();if(tier==null || !load()) return;
        String faction=faction();if(faction==null) {say("Rescue faction is not known yet. Open your reputation menu or select your faction in Rescue Solver settings.");return;}
        int variant=UnsClient.STATS.option("rescueVariant",0,2);
        var points=data.route(faction.equals("Mage")?"mage":"barb",tier,variant+1);
        if(points.isEmpty()) {say("No route data present for "+faction+" "+tier+"-rank Rescue Mission.");return;}
        parkour=new RescueRoutes.Progress(points);variantAtStart=variant;factionAtStart=faction;navigateStart();
    }
    private static void navigate(Vec3 point,String label,int color,String kind) {if(point==null) {say("Rescue navigation destination is missing from route data.");return;}target=point;targetLabel=label;targetColor=color;targetKind=kind;nextPath=0;lastPathPosition=null;path=List.of();}
    private static void navigateStart() {if(parkour!=null) navigate(parkour.points.getFirst(),"start of parkour",0xffffff55,"start");}
    private static void navigateAgent() {if(!agentPath() || !load()) return;String faction=faction();if(faction!=null) navigate(data.named("Undercover Agent ("+faction+")"),faction+" Undercover Agent",0xffaa00aa,"agent");}
    private static void navigateBoard(String reason) {if((!agentPath() && !hostagePath()) || !load()) return;String faction=faction();if(faction!=null) navigate(data.named("Quest Board ("+faction+")"),"Head back to Quest board, "+reason,0xffffffff,"board");else say("Select your faction in Rescue Solver settings to navigate to the Quest Board.");}
    static int color(int index,long now,boolean rainbow,int solid) {return rainbow?Color.HSBtoRGB((now%4000)/4000f-index/12f,1,.7f):solid;}
    private static int solidColor() {try{String hex=UnsClient.STATS.textOption("rescueSolidColor","3C0000FF").replace("#","").strip();return hex.matches("[0-9a-fA-F]{8}")?(int)Long.parseUnsignedLong(hex,16):0x3c0000ff;}catch(NumberFormatException e){return 0x3c0000ff;}}
    private static void platform(Vec3 location,int color,boolean moving) {int alpha=color>>>24;if(moving) alpha=Math.round(alpha*.6f);Gizmos.cuboid(new AABB(location,location.add(1,1,1)).inflate(moving?.004:.002),GizmoStyle.fill((color&0xffffff)|(alpha<<24)));}
    private static void render() {
        var mc=Minecraft.getInstance();if(!enabled() || mc.player==null || mc.level!=world || !crimson() || mc.gui.hud.isHidden()) return;
        if(target!=null) renderNavigation(mc);
        if(parkour==null || !hostagePath()) return;
        if(parkour.update(mc.player.position(),mc.player.onGround())) {stop();return;}
        if(!parkour.visible || parkour.current<0) return;
        int current=parkour.current,lookAhead=UnsClient.STATS.option("rescueLookAhead",1,10)+2;
        long now=System.currentTimeMillis();boolean rainbow=UnsClient.STATS.flag("rescueChroma",true);int solid=solidColor();
        var points=parkour.points;
        for(int i=current;i<Math.min(points.size(),current+lookAhead);i++) {
            platform(points.get(i),color(i,now,rainbow,solid),false);
            if(i+1<Math.min(points.size(),current+lookAhead)) Gizmos.line(RescueRoutes.center(points.get(i)),RescueRoutes.center(points.get(i+1)),color(i,now,rainbow,solid),5).setAlwaysOnTop();
        }
        Vec3 preview=parkour.preview(mc.player.position(),lookAhead);
        if(preview!=null) {int index=current+lookAhead;platform(preview,color(index,now,rainbow,solid),true);Gizmos.line(RescueRoutes.center(points.get(index-1)),RescueRoutes.center(preview),color(index-1,now,rainbow,solid),5).setAlwaysOnTop();}
    }
    private static void renderNavigation(Minecraft mc) {
        // Match the navigation renderer's purple/yellow/white world path and curved near segment.
        if(!path.isEmpty()) {
            int near=0;double distance=Double.MAX_VALUE;
            for(int i=0;i<path.size();i++) {double d=path.get(i).distanceToSqr(mc.player.position());if(d<distance) {distance=d;near=i;}}
            int end=near;double length=0;
            while(end+1<path.size() && length<8) {length+=path.get(end).distanceTo(path.get(end+1));end++;}
            Vec3 goal=path.get(end),tangent=end+1<path.size()?path.get(end+1).subtract(goal).normalize():goal.subtract(path.get(near)).normalize();
            Vec3 eye=mc.player.getEyePosition(),anchor=eye.add(0,-1,0).add(goal.subtract(eye).normalize().scale(.7));
            Vec3 control=goal.subtract(tangent.scale(anchor.distanceTo(goal)*.5)),previous=anchor;
            for(int i=1;i<=24;i++) {double t=i/24d;Vec3 next=anchor.scale((1-t)*(1-t)).add(control.scale(2*(1-t)*t)).add(goal.scale(t*t));Gizmos.line(previous,next,targetColor,6);previous=next;}
            for(int i=end;i+1<path.size();i++) Gizmos.line(path.get(i),path.get(i+1),targetColor,6);
        }
        Gizmos.cuboid(new AABB(target,target.add(1,1,1)),GizmoStyle.fill((targetColor&0xffffff)|0x60000000)).setAlwaysOnTop();
        Gizmos.billboardText(targetLabel,target.add(.5,1.7,.5),TextGizmo.Style.forColorAndCentered(targetColor).withScale(.8f)).setAlwaysOnTop();
    }
    private RescueSolver() {}
}
