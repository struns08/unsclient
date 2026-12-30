package dev.uns.client;

import java.util.*;
import java.text.NumberFormat;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.item.ItemStack;
import tech.thatgravyboat.skyblockapi.api.profile.items.sacks.SacksAPI;
import tech.thatgravyboat.skyblockapi.api.profile.profile.ProfileAPI;
import tech.thatgravyboat.skyblockapi.api.remote.hypixel.itemdata.ItemData;
import tech.thatgravyboat.skyblockapi.api.remote.hypixel.pricing.BazaarAPI;
import tech.thatgravyboat.skyblockapi.api.location.LocationAPI;

/** Counts one combined inventory+sack balance. It does not count sack events again. */
final class ForagingTracker {
    static final int MODULE=94,HUD=31;
    private static final int WIDTH=250,HEIGHT=122;
    private static ProfitLedger ledger=new ProfitLedger(ForagingSessionRules.ITEMS,ForagingSessionRules::packing);
    private static Map<String,Long> previous=Map.of();
    private static Object world,profile;
    private static long baselineUntil,lastTick,elapsed;
    private static double sessionXp;
    private static boolean running,menu;
    private static final DashboardTexture TEXTURE=new DashboardTexture("foraging_session");
    private static final SmoothCanvas CANVAS=new SmoothCanvas();
    private static int textureToken=-1;
    static boolean enabled() {return UnsClient.STATS.flag("foragingTracker",false);}
    static void init() {ClientTickEvents.END_CLIENT_TICK.register(ForagingTracker::tick);}
    static void reset() {
        ledger=new ProfitLedger(ForagingSessionRules.ITEMS,ForagingSessionRules::packing);
        previous=Map.of();world=null;profile=null;elapsed=lastTick=baselineUntil=0;
        sessionXp=0;menu=false;running=false;
    }
    private static boolean location() {
        var island=LocationAPI.INSTANCE.getIsland();
        return island!=null && List.of("HUB","THE_PARK","PRIVATE_ISLAND","GALATEA","TORRHUS_CANYON").contains(island.name());
    }
    private static void tick(Minecraft mc) {
        long now=System.nanoTime()/1_000_000;
        if(!enabled()) {if(running) reset();return;}
        if(!running) {reset();running=true;}
        Object currentProfile=ProfileAPI.INSTANCE.getProfileUuid();
        if(profile!=null && currentProfile!=null && !profile.equals(currentProfile)) {reset();running=true;}
        profile=currentProfile;
        boolean active=mc.player!=null && mc.level!=null && SkyblockContext.onSkyblock(mc) && location();
        if(active && lastTick!=0 && world==mc.level) elapsed+=Math.clamp(now-lastTick,0,1000);
        lastTick=active?now:0;
        if(!active) {world=null;return;}
        var inventory=ProfitTracker.readInventory(mc,SackValues::id);
        Map<String,Long> current=ForagingSessionRules.combined(inventory,SacksAPI.INSTANCE.getSackItems());
        boolean open=mc.gui.screen()!=null;
        if(world!=mc.level) {world=mc.level;baselineUntil=now+3000;}
        // Opening storage is a sync / transfer, not a harvested drop. Rebase on close.
        if(open || menu) baselineUntil=now+1500;
        if(!open && !menu && now>=baselineUntil) {
            ForagingSessionRules.changes(previous,current).forEach((id,difference)->ledger.change(id,difference,now));
        }
        previous=Map.copyOf(current);menu=open;ledger.settle(now);
    }
    static void skill(tech.thatgravyboat.skyblockapi.api.events.hypixel.SkillExpGainedEvent event) {
        var mc=Minecraft.getInstance();
        if(!enabled() || event.getSkill()!=tech.thatgravyboat.skyblockapi.api.remote.hypixel.HypixelSkillAPI.Skill.FORAGING
            || mc.player==null || !SkyblockContext.onSkyblock(mc) || !location()) return;
        if(!running) {reset();running=true;}
        if(event.getAmount()>0 && Float.isFinite(event.getAmount())) sessionXp+=event.getAmount();
    }
    static HudLayout.Bounds bounds(int w,int h) {return HudLayout.bounds(HUD,w,h,WIDTH,HEIGHT);}
    static void render(GuiGraphicsExtractor g,DeltaTracker delta) {
        var mc=Minecraft.getInstance();
        if(enabled() && mc.player!=null && mc.gui.screen()==null && SkyblockContext.onSkyblock(mc)
            && (!UnsClient.STATS.flag("foragingTrackerOnlyIslands",true) || location())) draw(g,bounds(g.guiWidth(),g.guiHeight()),false);
    }
    static void renderPreview(GuiGraphicsExtractor g,HudLayout.Bounds b) {draw(g,b,true);}
    private static void draw(GuiGraphicsExtractor g,HudLayout.Bounds b,boolean preview) {
        HudStyle.use(MODULE);Ui.theme(UnsClient.STATS.option("uiTheme",Ui.DEFAULT_THEME,Ui.THEMES.length));
        boolean background=UnsClient.STATS.flag("foragingTrackerBackground",true);
        if(background) {
            int token=HudStyle.token(Ui.ACCENT);
            if(token!=textureToken) {TEXTURE.resize(WIDTH*2,HEIGHT*2);CANVAS.begin(TEXTURE.pixels(),WIDTH*2,HEIGHT*2,2);HudStyle.panel(CANVAS,WIDTH,HEIGHT,Ui.ACCENT,"layers");CANVAS.end();TEXTURE.upload();textureToken=token;}
            TEXTURE.draw(g,b.x(),b.y(),b.width(),b.height());
        }
        var pose=g.pose();pose.pushMatrix();pose.translate(b.x(),b.y());pose.scale(b.width()/(float)WIDTH,b.height()/(float)HEIGHT);
        double wood=0,value=0;int missing=0;
        boolean bazaar=UnsClient.STATS.option("foragingTrackerPrice",0,2)==1;
        for(String id:ForagingSessionRules.ITEMS) {
            double amount=ledger.count(id);wood+=amount*(id.startsWith("ENCHANTED_")?160:1);if(amount<=0) continue;
            String legacy=ForagingSessionRules.legacyId(id);
            Double unit=null;
            if(bazaar) {var product=BazaarAPI.INSTANCE.getProduct(id);if(product==null) product=BazaarAPI.INSTANCE.getProduct(legacy);if(product!=null && product.getSellPrice()>0) unit=product.getSellPrice();}
            else {Float price=ItemData.INSTANCE.getNpcSellPrice(id);if(price==null) price=ItemData.INSTANCE.getNpcSellPrice(legacy);if(price!=null) unit=price.doubleValue();}
            if(unit!=null && Double.isFinite(unit) && unit>=0) value+=unit*amount;else missing++;
        }
        double xp=sessionXp;
        long time=preview?600000:elapsed;
        if(preview) {wood=3840;value=7680;xp=12000;missing=0;}
        var font=Minecraft.getInstance().font;
        HudFont.draw(g,font,HudFont.bold("FORAGING SESSION"),HudStyle.TITLE_X,8,Ui.ACCENT,false);
        metric(g,"Wood gained",number(wood),27,Ui.TEXT);
        metric(g,"Foraging XP",number(xp),41,Ui.OK);
        metric(g,"XP per hour",number(ProfitLedger.hourly(xp,time)),55,Ui.OK);
        metric(g,"Session profit",number(value)+(missing>0?"+":"")+" coins",69,HudStyle.GOLD);
        metric(g,"Profit per hour",number(ProfitLedger.hourly(value,time))+" coins",83,HudStyle.GOLD);
        metric(g,"Time elapsed",String.format(Locale.US,"%d:%02d:%02d",time/3600000,time/60000%60,time/1000%60),97,Ui.TEXT);
        HudFont.draw(g,font,HudFont.text(missing>0?"Some prices unavailable":bazaar?"Bazaar instant sell · session only":"NPC sell · session only"),10,111,Ui.MUTED,false);
        pose.popMatrix();
    }
    private static String number(double n) {return NumberFormat.getIntegerInstance(Locale.US).format(Math.floor(Math.max(0,n)));}
    private static void metric(GuiGraphicsExtractor g,String label,String value,int y,int color) {
        var font=Minecraft.getInstance().font;
        HudFont.draw(g,font,HudFont.text(label),10,y,Ui.MUTED,false);
        var fitted=HudFont.fit(value,WIDTH-112);HudFont.draw(g,font,fitted,WIDTH-10-font.width(fitted),y,color,false);
    }
    private ForagingTracker() {}
}
