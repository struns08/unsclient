package dev.uns.client;

import java.util.*;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelExtractionEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.network.chat.*;
import net.minecraft.ChatFormatting;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector4f;

/** Coordinates are detected at the final chat display layer, without changing
 * messages consumed by other modules or sending any commands to the server. */
public final class ChatWaypoints {
    static final int MODULE=95;
    private static final ChatWaypointBook BOOK=new ChatWaypointBook();
    private record Hit(String id,int left,int top,int width,int height) {
        boolean contains(double x,double y) {return x>=left && y>=top && x<left+width && y<top+height;}
    }
    private static Object world;
    private static List<Hit> hits=List.of();
    private static long drawnAt;
    static boolean enabled() {return UnsClient.STATS.flag("chatWaypoints",true);}
    private static long now() {return System.nanoTime()/1000000;}
    private static boolean available() {
        var mc=Minecraft.getInstance();return enabled() && mc.player!=null && mc.level!=null && SkyblockContext.onSkyblock(mc);
    }
    private static void syncWorld() {
        Object next=Minecraft.getInstance().level;
        if(world!=next) {BOOK.clearWorld();hits=List.of();world=next;}
    }
    static void init() {
        ClientTickEvents.END_CLIENT_TICK.register(mc->{syncWorld();if(!available()) {BOOK.clearWorld();hits=List.of();}else BOOK.snapshot(now());});
        ClientCommandRegistrationCallback.EVENT.register((dispatcher,access)->dispatcher.register(
            ClientCommands.literal("cwaypoint").executes(context->{feedback("Use /cwaypoint clear to remove all chat waypoints.");return 1;})
                .then(ClientCommands.literal("clear").executes(context->{clear(true);return 1;}))
                .then(ClientCommands.literal("show").then(ClientCommands.argument("id",com.mojang.brigadier.arguments.StringArgumentType.word())
                    .executes(context->show(context.getArgument("id",String.class)))))));
        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("uns","chat_waypoints"),ChatWaypoints::render);
        LevelExtractionEvents.END_EXTRACTION.register(context->drawLines());
        ScreenEvents.AFTER_INIT.register((client,screen,w,h)->{
            if(screen instanceof ChatScreen) ScreenEvents.afterExtract(screen).register((s,g,mx,my,delta)->draw(g));
        });
    }
    public static Component decorate(Component original) {
        if(!available()) return original;
        String plain=original.getString();
        if(plain.replaceAll("§.","").stripLeading().startsWith("[UNS]")) return original;
        var coords=ChatWaypointRules.parse(plain);if(coords.isEmpty()) return original;
        syncWorld();String id=BOOK.offer(coords.get(),now());
        return Component.empty().append(original.copy()).append(Component.literal("\n")).append(prompt(id,coords.get()));
    }
    static Component prompt(String id,ChatWaypointRules.Coordinates coords) {
        Component button=Component.literal("[SHOW WAYPOINT]").withStyle(style->style.withColor(ChatFormatting.BLUE).withBold(true)
            .withClickEvent(new ClickEvent.RunCommand("/cwaypoint show "+id))
            .withHoverEvent(new HoverEvent.ShowText(ChatMessages.message("Show "+coords.label()+" for 60 seconds."))));
        Component prompt=ChatMessages.prefix()
            .append(Component.literal("Display waypoint ").withStyle(ChatFormatting.WHITE).withStyle(style->style.withBold(false)))
            .append(button).setStyle(Style.EMPTY.withBold(false));
        return prompt;
    }
    private static int show(String id) {
        syncWorld();
        if(!available()) {feedback("Enable Chat Waypoints in General modules while in SkyBlock.");return 0;}
        if(!BOOK.show(id,now())) {feedback("That waypoint button expired or belongs to another world.");return 0;}
        feedback("Chat waypoint displayed for 60 seconds. Shift-left-click its marker to remove it.");return 1;
    }
    static void clear(boolean notify) {
        int count=BOOK.clearActive();hits=List.of();
        if(notify) feedback("Cleared "+count+" chat waypoint"+(count==1?".":"s."));
    }
    private static void feedback(String text) {
        var player=Minecraft.getInstance().player;if(player!=null) player.sendSystemMessage(ChatMessages.message(text));
    }
    public static boolean dismissAt(double x,double y) {
        var mc=Minecraft.getInstance();
        if(!available() || mc.gui.hud.isHidden() || now()-drawnAt>300 || mc.gui.screen()!=null && !(mc.gui.screen() instanceof ChatScreen)) return false;
        syncWorld();
        for(int i=hits.size()-1;i>=0;i--) {
            Hit hit=hits.get(i);
            if(hit.contains(x,y) && BOOK.remove(hit.id)) {hits=List.of();feedback("Chat waypoint removed.");return true;}
        }return false;
    }
    private static void render(GuiGraphicsExtractor g,DeltaTracker delta) {
        if(Minecraft.getInstance().gui.screen()==null) draw(g);
    }
    static List<Vec3> lineTargets(List<ChatWaypointBook.Waypoint> points,long time,boolean showLines) {
        if(!showLines)return List.of();
        return points.stream().filter(point->time<point.expires()).map(point->{var c=point.coords();return new Vec3(c.x()+.5,c.y()+.5,c.z()+.5);}).toList();
    }
    private static void drawLines() {
        if(!available())return;
        syncWorld();var mc=Minecraft.getInstance();if(mc.gui.hud.isHidden())return;
        long time=now();var targets=lineTargets(BOOK.snapshot(time),time,UnsClient.STATS.flag("chatWaypointLine",true));
        if(targets.isEmpty())return;
        int color=VisualFeatures.color(UnsClient.STATS.option("chatWaypointColor",4,VisualFeatures.PALETTE.length));
        for(var destination:targets)NavigationLineRenderer.draw(List.of(destination),mc.player,color,false);
    }
    private static void draw(GuiGraphicsExtractor g) {
        hits=List.of();if(!available()) return;
        syncWorld();var mc=Minecraft.getInstance();if(mc.gui.hud.isHidden()) return;
        HudStyle.use(MODULE);Ui.theme(UnsClient.STATS.option("uiTheme",Ui.DEFAULT_THEME,Ui.THEMES.length));
        var camera=mc.gameRenderer.mainCamera();var eye=camera.position();
        var projection=camera.getViewRotationProjectionMatrix(new Matrix4f());
        int color=VisualFeatures.color(UnsClient.STATS.option("chatWaypointColor",4,VisualFeatures.PALETTE.length));
        long time=now();var regions=new ArrayList<Hit>();
        for(var point:BOOK.snapshot(time)) {
            var coord=point.coords();var destination=new Vec3(coord.x()+.5,coord.y()+.5,coord.z()+.5);
            var offset=destination.subtract(eye);
            var clip=new Vector4f((float)offset.x,(float)offset.y,(float)offset.z,1).mul(projection);
            var anchor=ChatWaypointRules.anchor(g.guiWidth(),g.guiHeight(),clip.x,clip.y,clip.w);if(anchor==null) continue;
            long distance=Math.round(offset.length()),seconds=Math.max(1,(point.expires()-time+999)/1000);
            int width=Math.min(218,Math.max(80,g.guiWidth()-16)),height=mc.gui.screen() instanceof ChatScreen?41:30;
            int left=Math.clamp(Math.round(anchor.x())-width/2,4,Math.max(4,g.guiWidth()-width-4));
            int top=Math.clamp(Math.round(anchor.y())+7,4,Math.max(4,g.guiHeight()-height-4));
            for(Hit other:regions) if(left<other.left+other.width && left+width>other.left && top<other.top+other.height && top+height>other.top)
                top=Math.min(Math.max(4,g.guiHeight()-height-4),other.top+other.height+2);
            HudStyle.graphicsFrame(g,left,top,width,height);
            Component title=Component.empty()
                .append(Component.literal("[UNS] ").withStyle(ChatFormatting.DARK_PURPLE,ChatFormatting.BOLD))
                .append(Component.literal("Chat waypoint").withStyle(style->style.withColor(color).withBold(false)));
            HudFont.draw(g,mc.font,HudFont.styled(title),left+6,top+5,color,false);
            HudFont.draw(g,mc.font,HudFont.fit(coord.label()+" · "+distance+"m · "+seconds+"s",width-12),left+6,top+17,Ui.TEXT,false);
            if(height>30) HudFont.draw(g,mc.font,HudFont.fit("Shift + left-click to remove",width-12),left+6,top+29,Ui.MUTED,false);
            g.fill(Math.round(anchor.x())-2,Math.round(anchor.y())-2,Math.round(anchor.x())+2,Math.round(anchor.y())+2,color);
            regions.add(new Hit(point.id(),left,top,width,height));
        }
        hits=List.copyOf(regions);drawnAt=time;
    }
    private ChatWaypoints() {}
}
