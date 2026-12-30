package dev.uns.client;

import java.util.*;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import tech.thatgravyboat.skyblockapi.api.profile.profile.ProfileAPI;

final class SlayerSessionSummary {
    static final int MODULE=97,HUD=32;
    private static SlayerSessionRules.Session session=new SlayerSessionRules.Session();
    private static final List<String> MATERIALS=List.of("REVENANT_FLESH","TARANTULA_WEB","WOLF_TOOTH","NULL_SPHERE","DERELICT_ASHE","HEMOVIBE");
    private static ProfitLedger materials=new ProfitLedger(MATERIALS,ProfitTracker::recipePacking);
    private static Map<String,Long> previousMaterials=Map.of();
    private static long baselineUntil;
    private static boolean menuOpen;
    private static Object world,profile;
    private static long lastKilled,pendingCostAt,recentLossAt;
    private static double recentLoss;
    private static String quest="";
    private static int ticks,unknownCosts,unpricedDrops;
    private static boolean wasEnabled;
    private static boolean preBossSeen;
    static boolean enabled() {return UnsClient.STATS.flag("slayerSessionSummary",false);}
    static void reset() {session=new SlayerSessionRules.Session();materials=new ProfitLedger(MATERIALS,ProfitTracker::recipePacking);previousMaterials=Map.of();baselineUntil=0;menuOpen=preBossSeen=false;world=null;profile=null;lastKilled=pendingCostAt=recentLossAt=0;recentLoss=0;quest="";unknownCosts=unpricedDrops=0;}
    static void init() {ClientTickEvents.END_CLIENT_TICK.register(SlayerSessionSummary::tick);}
    private static void tick(Minecraft mc) {
        if(!enabled()) {if(wasEnabled) reset();wasEnabled=false;return;}wasEnabled=true;
        if(mc.level==null || mc.player==null || !SkyblockContext.onSkyblock(mc)) {world=null;session.fail();return;}
        Object current=ProfileAPI.INSTANCE.getProfileUuid();if(profile!=null && current!=null && !profile.equals(current)) reset();profile=current;
        if(world!=mc.level) {world=mc.level;session.fail();quest="";lastKilled=pendingCostAt=recentLossAt=0;recentLoss=0;preBossSeen=false;baselineUntil=System.currentTimeMillis()+3000;}
        if(ticks++%5!=0) return;
        var lines=SkyblockContext.scoreboardLines(mc);boolean slain=false,spawn=false;String next="";
        for(String line:lines) {
            if(SlayerMessages.completed(line)) slain=true;
            if(line.equalsIgnoreCase("Slay the boss!")) spawn=true;
            if(line.matches(".*(?:Revenant Horror|Atoned Horror|Tarantula Broodfather|Conjoined Brood|Sven Packmaster|Voidgloom Seraph|Inferno Demonlord|Riftstalker Bloodfiend) (?:I|II|III|IV|V).*")) next=line;
        }
        long now=System.currentTimeMillis();
        if(!next.isEmpty()) quest=next;
        if(slain) {if(session.complete(now)) {lastKilled=now;preBossSeen=false;}}
        else if(spawn) {
            if(session.finished && now-lastKilled>2000) {session.start();if(pendingCostAt==0 && now-session.paidAt>3000) unknownCosts++;}
            if(!session.finished && !session.active) session.active=true;
            if(preBossSeen) session.spawn(now); // Joining mid-fight does not invent a full fight time.
        }
        else if(!next.isEmpty() && !session.active && !session.finished) session.start();
        if(!next.isEmpty() && !spawn && !slain && now-lastKilled>2000) preBossSeen=true;
        if(pendingCostAt!=0 && now-pendingCostAt>3000) {pendingCostAt=0;unknownCosts++;}
        var inventory=ProfitTracker.readInventory(mc,SackValues::id);
        var sacks=tech.thatgravyboat.skyblockapi.api.profile.items.sacks.SacksAPI.INSTANCE.getSackItems();
        Map<String,Long> counts=new HashMap<>();for(String id:MATERIALS) counts.put(id,inventory.getOrDefault(id,0L)+sacks.getOrDefault(id,0));
        boolean open=mc.gui.screen()!=null;if(open || menuOpen) baselineUntil=now+1500;
        if(now>=baselineUntil && !open && !menuOpen && (session.active || now-lastKilled<15000))
            ForagingSessionRules.changes(previousMaterials,counts).forEach((id,difference)->materials.change(id,difference,now));
        previousMaterials=counts;menuOpen=open;materials.settle(now);
    }
    static void chat(String raw) {
        if(!enabled() || ActualGameChat.isPlayerMessage(raw)) return;
        var mc=Minecraft.getInstance();if(mc.player==null || !SkyblockContext.onSkyblock(mc)) return;
        Object current=ProfileAPI.INSTANCE.getProfileUuid();if(profile!=null && current!=null && !profile.equals(current)) reset();profile=current;
        if(world!=mc.level) {world=mc.level;session.fail();quest="";lastKilled=pendingCostAt=recentLossAt=0;recentLoss=0;preBossSeen=false;baselineUntil=System.currentTimeMillis()+3000;}
        String clean=SlayerMessages.clean(raw);long now=System.currentTimeMillis();
        if(clean.equals("SLAYER QUEST STARTED!")) {
            session.start();pendingCostAt=now;preBossSeen=true;
            if(session.paidAt>0 && now-session.paidAt<1500) pendingCostAt=0;
            else if(now-recentLossAt<1500 && recentLoss>0) {charge(recentLoss,now);recentLoss=0;}
        }
        if(SlayerMessages.spawned(clean)) {if(session.finished) session.start();session.spawn(now);}
        if(SlayerMessages.completed(clean)) {if(session.complete(now)) lastKilled=now;preBossSeen=false;}
        if(SlayerMessages.failed(clean)) {session.fail();preBossSeen=false;}
        Double bank=SlayerSessionRules.bankCost(clean);if(bank!=null) charge(bank,now);
    }
    private static void charge(double amount,long now) {session.paid(amount,now);pendingCostAt=0;}
    static void purse(double old,double current) {
        var mc=Minecraft.getInstance();if(!enabled() || mc.player==null || world!=mc.level || !SkyblockContext.onSkyblock(mc)) return;double loss=old-current;if(loss<=0 || loss>350000 || !Double.isFinite(loss)) return;
        long now=System.currentTimeMillis();recentLoss=loss;recentLossAt=now;
        if(pendingCostAt!=0 && now-pendingCostAt<=3000) {charge(loss,now);recentLoss=0;}
    }
    static void drop(String id,long count) {
        if(!enabled() || world!=Minecraft.getInstance().level || !session.active && System.currentTimeMillis()-lastKilled>15000) return;
        if(MATERIALS.contains(id)) return; // Base materials come from one combined balance, not chat again.
        Double value=RareDropTitle.totalPrice(id,count,UnsClient.STATS.option("slayerSessionPrice",0,2)==1);if(value!=null) session.drops+=value;else unpricedDrops++;
    }
    static HudLayout.Bounds bounds(int w,int h) {return HudLayout.bounds(HUD,w,h,248,114);}
    static void render(GuiGraphicsExtractor g,DeltaTracker delta) {
        var mc=Minecraft.getInstance();if(enabled() && mc.player!=null && mc.gui.screen()==null && SkyblockContext.onSkyblock(mc)) draw(g,bounds(g.guiWidth(),g.guiHeight()),false);
    }
    static void preview(GuiGraphicsExtractor g,HudLayout.Bounds b) {draw(g,b,true);}
    private static void draw(GuiGraphicsExtractor g,HudLayout.Bounds b,boolean preview) {
        HudStyle.use(MODULE);Ui.theme(UnsClient.STATS.option("uiTheme",Ui.DEFAULT_THEME,Ui.THEMES.length));
        var pose=g.pose();pose.pushMatrix();pose.translate(b.x(),b.y());pose.scale(b.width()/248f,b.height()/114f);
        if(UnsClient.STATS.flag("slayerSessionBackground",true)) HudStyle.graphicsFrame(g,0,0,248,114);
        var font=Minecraft.getInstance().font;
        HudFont.draw(g,font,HudFont.bold("SLAYER SESSION"),8,8,Ui.ACCENT,false);
        double dropValue=session.drops;boolean missingPrices=unpricedDrops>0;
        for(String id:MATERIALS) {long count=(long)materials.count(id);Double value=RareDropTitle.totalPrice(id,count,UnsClient.STATS.option("slayerSessionPrice",0,2)==1);if(value!=null) dropValue+=value;else if(count>0) missingPrices=true;}
        String[] labels={"Bosses slain","Average kill time","Quest costs","Drop value","Net value"};
        String[] values={""+(preview?12:session.kills),preview?"18.3s":session.timed==0?"Not timed":String.format(Locale.US,"%.2fs",session.averageSeconds()),coins(preview?600000:session.costs),coins(preview?840000:dropValue),coins(preview?240000:dropValue-session.costs)};
        for(int i=0;i<labels.length;i++) {HudFont.draw(g,font,HudFont.text(labels[i]),8,26+i*14,Ui.MUTED,false);var text=HudFont.text(values[i]);HudFont.draw(g,font,text,240-font.width(text),26+i*14,i>=2?HudStyle.GOLD:Ui.TEXT,false);}
        String note=unknownCosts>0?unknownCosts+" quest payment(s) not observed":"Observed payments · session only";
        if(missingPrices) note=unknownCosts>0?unknownCosts+" payments unobserved · missing prices":"Some drop prices unavailable";
        HudFont.draw(g,font,HudFont.fit(note,232),8,100,Ui.MUTED,false);pose.popMatrix();
    }
    private static String coins(double value) {return java.text.NumberFormat.getIntegerInstance(Locale.US).format(value)+" coins";}
    private SlayerSessionSummary() {}
}
