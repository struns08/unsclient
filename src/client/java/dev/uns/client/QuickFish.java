package dev.uns.client;

import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.item.Items;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.world.phys.Vec3;

/** Fishing ding sequence and session statistics. */
public final class QuickFish {
    private static boolean active;
    private static volatile boolean catching;
    private static volatile int state;
    private static int catches;
    private static long lastStep,startedAt;
    private static long nextTriggerAt;
    private static Object sessionWorld,sessionConnection,lastHook;
    private static long lastCastAt;
    private static final long IDLE_TIMEOUT=5*60*1000L;
    private static final long CATCH_COOLDOWN=1000;
    private static long recastInterval;
    private static Object reeledHook;
    private static Object lavaHook;
    private static long lavaEnteredAt;
    private static final int WIDTH=230,HEIGHT=80;
    private static final DashboardTexture PANEL=new DashboardTexture("quick_fish");
    private static final SmoothCanvas CANVAS=new SmoothCanvas();
    private static int panelColor;
    private QuickFish() {}
    public static void onSound(ClientboundSoundPacket packet) {
        var client=Minecraft.getInstance();
        if(!active || client.player==null || catching || state!=0
                || System.currentTimeMillis()<nextTriggerAt || client.player.fishing==null
                || !packet.getSound().value().location().getPath().equals("block.note_block.pling")) return;
        // Lava-entry sounds must not be mistaken for a bite on a freshly cast hook.
        if(inLava(client) && (lavaHook!=client.player.fishing || lavaEnteredAt==0
                || System.currentTimeMillis()-lavaEnteredAt<750 || packet.getPitch()!=1f || packet.getVolume()!=1f)) return;
        Vec3 position=new Vec3(packet.getX(),packet.getY(),packet.getZ());
        if(!position.closerThan(client.player.position(),2)
                && !position.closerThan(client.player.fishing.position(),2)) return;
        catching=true;
        if(UnsClient.STATS.flag("quickFishDetectionChat",true))
            message("Fish detected! (Fishing ding)");
    }
    private static boolean inLava(Minecraft client) {
        var hook=client.player.fishing;
        return hook!=null && (hook.isInLava()
            || client.level.getFluidState(hook.blockPosition()).is(net.minecraft.tags.FluidTags.LAVA)
            || client.level.getFluidState(hook.blockPosition().below()).is(net.minecraft.tags.FluidTags.LAVA));
    }
    static void tick(Minecraft client) {
        if(!UnsClient.STATS.flag("quickFish",false) || client.player==null || client.level==null) {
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
                active=true;catching=false;state=0;lastStep=0;nextTriggerAt=0;catches=0;startedAt=now;
                message("Quick Fish started.");
            }
        }
        lastHook=hook;
        if(hook!=lavaHook) {lavaHook=hook;lavaEnteredAt=0;}
        if(hook!=null && lavaEnteredAt==0 && inLava(client)) lavaEnteredAt=now;
        if(!active) return;
        if(client.gui.screen()!=null || !client.player.getMainHandItem().is(Items.FISHING_ROD)) {
            if(catching) client.options.keyUse.setDown(false);
            catching=false;state=0;return;
        }
        if(!catching) return;
        if(state==0) {
            int delay=100+UnsClient.STATS.option("quickFishInterval",0,201);
            double variation=UnsClient.STATS.flag("quickFishVariation",true)?.1:0;
            recastInterval=Math.round(delay*(1+(Math.random()-.5)*2*variation));
            reeledHook=client.player.fishing;
            useRod(client);
            lastStep=now;state=2;
            return;
        }
        if(now-lastStep<recastInterval) return;
        if(client.player.fishing==reeledHook && reeledHook!=null) {
            // Never mistake the old hook for a successful recast or reel it twice.
            if(now-lastStep>3000) {
                catching=false;state=0;reeledHook=null;nextTriggerAt=now+CATCH_COOLDOWN;
                message("Quick Fish: hook did not clear after reeling in. Cast manually to continue.");
            }
            return;
        }
        // A manual cast during the wait already supplied the new hook.
        if(client.player.fishing==null) useRod(client);
        state=0;catching=false;reeledHook=null;recordCatch();
        nextTriggerAt=now+CATCH_COOLDOWN;
    }
    private static void useRod(Minecraft client) {
        var use=(dev.uns.client.mixin.MinecraftUseAccess)client;
        use.uns$setUseDelay(0);
        use.uns$useItem();
    }
    private static void stop(Minecraft client) {
        if(catching) client.options.keyUse.setDown(false);
        boolean wasActive=active;
        active=false;catching=false;state=0;nextTriggerAt=0;reeledHook=null;
        if(wasActive) {
            if(hudStyle()==2) reportStats();
            message("Quick Fish stopped. Cast your rod to start a new session.");
        }
    }
    static void reset(Minecraft client) {
        stop(client);
        sessionWorld=null;sessionConnection=null;lastHook=null;lastCastAt=0;
        lavaHook=null;lavaEnteredAt=0;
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
        if(!active || client.player==null || client.gui.screen()!=null || hudStyle()==2) return;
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
