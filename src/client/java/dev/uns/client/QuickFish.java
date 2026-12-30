package dev.uns.client;

import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.item.Items;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.world.phys.Vec3;
import tech.thatgravyboat.skyblockapi.api.location.LocationAPI;

/** Fishing ding sequence and session statistics. */
public final class QuickFish {
    private static boolean active;
    private static final QuickFishCycle CYCLE=new QuickFishCycle();
    private static int catches;
    private static long startedAt;
    private static Object sessionWorld,sessionConnection,lastHook;
    private static long lastCastAt;
    private static final long IDLE_TIMEOUT=5*60*1000L;
    private static final int WIDTH=230,HEIGHT=80;
    private static final DashboardTexture PANEL=new DashboardTexture("quick_fish");
    private static final SmoothCanvas CANVAS=new SmoothCanvas();
    private static int panelColor;
    private QuickFish() {}
    static boolean allowedOnIsland(String island) {return !"KUUDRA".equals(island);}
    private static boolean locationAllowed() {
        var island=LocationAPI.INSTANCE.getIsland();return allowedOnIsland(island==null?null:island.name());
    }
    public static void onSound(ClientboundSoundPacket packet) {
        var client=Minecraft.getInstance();
        if(!active) return;
        if(!locationAllowed()) {reset(client);return;}
        if(!UnsClient.STATS.flag("quickFish",false) || client.player==null || client.level==null || client.gui.screen()!=null
                || !client.player.getMainHandItem().is(Items.FISHING_ROD) || client.player.fishing==null || client.player.fishing.isRemoved()
                || !packet.getSound().value().location().getPath().equals("block.note_block.pling")) return;
        if(Math.abs(packet.getPitch()-1f)>.001f || Math.abs(packet.getVolume()-1f)>.001f) return;
        Vec3 position=new Vec3(packet.getX(),packet.getY(),packet.getZ());
        if(!position.closerThan(client.player.position(),2)
                && !position.closerThan(client.player.fishing.position(),2)) return;
        if(!settledInFluid(client) || !CYCLE.bite(client.player.fishing,clock())) return;
        if(UnsClient.STATS.flag("quickFishDetectionChat",true))
            message("Fish detected! (Fishing ding)");
    }
    private static long clock() {return System.nanoTime()/1000000;}
    private static boolean settledInFluid(Minecraft client) {
        var hook=client.player.fishing;
        return hook!=null && (hook.isInWater() || hook.isInLava()
            || !client.level.getFluidState(hook.blockPosition()).isEmpty()
            || !client.level.getFluidState(hook.blockPosition().below()).isEmpty());
    }
    static void tick(Minecraft client) {
        if(!UnsClient.STATS.flag("quickFish",false) || client.player==null || client.level==null || !locationAllowed()) {
            reset(client);
            return;
        }
        long now=System.currentTimeMillis();
        if(sessionWorld!=client.level || sessionConnection!=client.getConnection()) {
            reset(client);
            sessionWorld=client.level;sessionConnection=client.getConnection();
            // A hook already present while changing worlds must not restart the old session.
            lastHook=client.player.fishing;
            return;
        }
        if(active && now-lastCastAt>=IDLE_TIMEOUT) stop(client);
        Object hook=client.player.fishing;
        if(hook!=null && hook!=lastHook) {
            lastCastAt=now;
            if(!active && client.gui.screen()==null && client.player.getMainHandItem().is(Items.FISHING_ROD)) {
                active=true;CYCLE.reset();catches=0;startedAt=now;
                message("Quick Fish started.");
            }
        }
        lastHook=hook;
        // A fishing rod is a click action. Treat a held right mouse button as
        // one tap so vanilla's held-use repeats cannot fight the catch cycle.
        if(client.gui.screen()==null && client.player.getMainHandItem().is(Items.FISHING_ROD)) client.options.keyUse.setDown(false);
        if(!active) return;
        if(client.gui.screen()!=null || !client.player.getMainHandItem().is(Items.FISHING_ROD)) {
            CYCLE.cancel(hook);return;
        }
        int delay=100+UnsClient.STATS.option("quickFishInterval",0,201);
        double variation=UnsClient.STATS.flag("quickFishVariation",true)?.1:0;
        long interval=Math.round(delay*(1+(Math.random()-.5)*2*variation));
        var action=CYCLE.step(hook,settledInFluid(client),clock(),interval);
        if(action==QuickFishCycle.Action.REEL || action==QuickFishCycle.Action.CAST) useRod(client);
        else if(action==QuickFishCycle.Action.PAUSE) message("Quick Fish paused: hook update timed out. Cast manually to continue.");
        if(CYCLE.consumeCatch()) recordCatch();
    }
    private static boolean useRod(Minecraft client) {
        if(!locationAllowed() || client.player==null || client.gameMode==null || !client.player.getMainHandItem().is(Items.FISHING_ROD)) {reset(client);return false;}
        client.options.keyUse.setDown(false);while(client.options.keyUse.consumeClick()) {}
        // Exactly one main-hand interaction, without resetting Minecraft's
        // global use delay or trying the offhand as well.
        client.gameMode.useItem(client.player,net.minecraft.world.InteractionHand.MAIN_HAND);
        client.player.swing(net.minecraft.world.InteractionHand.MAIN_HAND,
            client.player.getMainHandItem().getInteractAnimation(),false);
        return true;
    }
    private static void stop(Minecraft client) {
        if(CYCLE.busy()) client.options.keyUse.setDown(false);
        boolean wasActive=active;
        active=false;CYCLE.reset();
        if(wasActive) {
            if(hudStyle()==2) reportStats();
            message(locationAllowed()?"Quick Fish stopped. Cast your rod to start a new session.":"Quick Fish stopped: disabled inside Kuudra.");
        }
    }
    static void reset(Minecraft client) {
        stop(client);
        sessionWorld=null;sessionConnection=null;lastHook=null;lastCastAt=0;
    }
    private static void message(String text) {
        var player=Minecraft.getInstance().player;
        if(player!=null) player.sendSystemMessage(ChatMessages.message(text));
    }
    static int hudStyle() {return UnsClient.STATS.option("quickFishHudStyle",0,3);}
    private static void recordCatch() {
        catches++;
        if(hudStyle()==2) reportStats();
    }
    private static void reportStats() {
        long elapsed=Math.max(0,System.currentTimeMillis()-startedAt);
        double hours=elapsed/3600000.0;
        message(String.format(Locale.US,"Time Elapsed: %02d:%02d | Total Catches: %d | Catches per hour: %d",
            elapsed/60000,elapsed/1000%60,catches,hours>.0001?(int)(catches/hours):0));
    }
    static void render(GuiGraphicsExtractor g,DeltaTracker delta) {
        var client=Minecraft.getInstance();
        if(!active || !locationAllowed() || client.player==null || client.gui.screen()!=null || hudStyle()==2) return;
        long elapsed=Math.max(0,System.currentTimeMillis()-startedAt);
        draw(g,bounds(g.guiWidth(),g.guiHeight()),elapsed,catches);
    }
    private static int hudHeight() {return HEIGHT;}
    static HudLayout.Bounds bounds(int width,int height) {return HudLayout.bounds(14,width,height,WIDTH,hudHeight());}
    static void renderPreview(GuiGraphicsExtractor g,HudLayout.Bounds bounds) {draw(g,bounds,125000,12);}
    private static void draw(GuiGraphicsExtractor g,HudLayout.Bounds bounds,long elapsed,int catches) {
        HudStyle.use(43);
        var client=Minecraft.getInstance();
        double hours=elapsed/3600000.0;
        var pose=g.pose();pose.pushMatrix();pose.translate(bounds.x(),bounds.y());
        int height=hudHeight();
        pose.scale(bounds.width()/(float)WIDTH,bounds.height()/(float)height);
        Ui.theme(UnsClient.STATS.option("uiTheme",Ui.DEFAULT_THEME,Ui.THEMES.length));
        if(hudStyle()==0) {
            int key=HudStyle.token(Ui.ACCENT)^height;
            if(panelColor!=key) {
                PANEL.resize(WIDTH*2,height*2);
                CANVAS.begin(PANEL.pixels(),WIDTH*2,height*2,2);
                HudStyle.panel(CANVAS,WIDTH,height,Ui.ACCENT,"fish");
                CANVAS.end();PANEL.upload();panelColor=key;
            }
            PANEL.draw(g,0,0,WIDTH,height);
        }
        HudFont.draw(g,client.font,HudFont.bold("QUICK FISH"),HudStyle.TITLE_X,9,Ui.ACCENT,false);
        String[] labels={"Time Elapsed","Total Catches","Catches per hour"};
        String[] values={String.format(Locale.US,"%02d:%02d",elapsed/60000,elapsed/1000%60),
            Integer.toString(catches),Integer.toString(hours>.0001?(int)(catches/hours):0)};
        int first=0;
        for(int i=first;i<labels.length;i++) {
            var label=HudFont.text(labels[i]);
            var value=HudFont.text(values[i]);
            HudFont.draw(g,client.font,label,10,30+(i-first)*14,HudStyle.LABEL,false);
            HudFont.draw(g,client.font,value,WIDTH-10-client.font.width(value),30+(i-first)*14,Ui.ACCENT,false);
        }
        pose.popMatrix();
    }
}
