package dev.uns.client;

import java.util.*;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.inventory.ChestMenu;
import tech.thatgravyboat.skyblockapi.api.events.info.TabWidgetChangeEvent;
import tech.thatgravyboat.skyblockapi.api.events.info.TabWidget;
import tech.thatgravyboat.skyblockapi.api.profile.profile.ProfileAPI;
import tech.thatgravyboat.skyblockapi.api.location.LocationAPI;

/** Server Pity widget/menu mirror, partitioned by account and SkyBlock profile. */
final class VanquisherTracker {
    static final int MODULE=104,HUD=33,WIDTH=220,HEIGHT=79;
    private static VanquisherPityRules.Progress progress;
    private static String key="";
    private static Object world;
    private static Object menuScreen;
    private static VanquisherPityRules.Progress menuProgress;
    private static long lastPoll,savedAt;
    private static boolean dirty,fresh;
    static boolean enabled() {return UnsClient.STATS.flag("vanquisherTracker",false);}
    static void init() {ClientTickEvents.END_CLIENT_TICK.register(VanquisherTracker::tick);}
    private static boolean context(Minecraft mc) {
        if(mc.player==null || !SkyblockContext.onSkyblock(mc)) return false;
        var profile=ProfileAPI.INSTANCE.getProfileUuid();
        if(profile==null) return false;
        String next="vanquisher."+mc.player.getUUID()+"."+profile;
        if(!next.equals(key)) {
            flush();key=next;progress=null;fresh=false;menuScreen=null;menuProgress=null;
            String value=UnsClient.STATS.textOption(key,"");
            try {String[] p=value.split(":");double n=Double.parseDouble(p[0]);if(Double.isFinite(n)&&n>=0&&n<=750) progress=new VanquisherPityRules.Progress(n,Boolean.parseBoolean(p[1]));} catch(RuntimeException ignored) {}
        }
        if(world!=mc.level) {world=mc.level;fresh=false;menuScreen=null;menuProgress=null;}
        return true;
    }
    private static void accept(VanquisherPityRules.Progress next) {
        if(next==null) return;
        fresh=true;
        if(!next.equals(progress)) {progress=next;dirty=true;}
    }
    private static void flush() {
        if(dirty&&!key.isEmpty()&&progress!=null) {
            UnsClient.STATS.setTextOption(key,progress.kills()+":"+progress.exact());
            UnsClient.STATS.save();dirty=false;savedAt=System.currentTimeMillis();
        }
    }
    static void widgetUpdate(TabWidgetChangeEvent event) {
        if(event.getWidget()==TabWidget.PITY && context(Minecraft.getInstance())) accept(VanquisherPityRules.parse(event.getNew(),false));
    }
    static void chat(String message) {
        if(VanquisherPityRules.clean(message).equals("A Vanquisher is spawning nearby!") && context(Minecraft.getInstance())) {
            accept(new VanquisherPityRules.Progress(0,true));flush();
        }
    }
    private static void tick(Minecraft mc) {
        long now=System.currentTimeMillis();
        if(dirty && (mc.level==null || now-savedAt>=5000)) flush();
        if(!enabled() || now-lastPoll<250) return;
        lastPoll=now;
        if(!context(mc)) {fresh=false;return;}
        if(mc.gui.screen() instanceof AbstractContainerScreen<?> gui && gui.getMenu() instanceof ChestMenu menu
                && VanquisherPityRules.clean(gui.getTitle().getString()).toLowerCase(Locale.ROOT).contains("pity")) {
            if(menuScreen!=gui) {menuScreen=gui;menuProgress=null;}
            for(int i=0;i<menu.getRowCount()*9;i++) {
                var item=menu.getSlot(i).getItem();
                if(!item.getHoverName().getString().toLowerCase(Locale.ROOT).contains("vanquisher")) continue;
                var lore=item.get(DataComponents.LORE);
                if(lore!=null) {
                    var sample=VanquisherPityRules.parse(lore.lines().stream().map(c->c.getString()).toList(),true);
                    if(sample!=null && !sample.equals(menuProgress)) {menuProgress=sample;accept(sample);}
                }
            }
        } else {menuScreen=null;menuProgress=null;}
        // Widgets arrive through widgetUpdate; replaying their cached lines here could
        // overwrite a newer Pity menu snapshot or a just-observed personal spawn.
    }
    static HudLayout.Bounds bounds(int w,int h) {return HudLayout.bounds(HUD,w,h,WIDTH,HEIGHT);}
    static void render(GuiGraphicsExtractor g,DeltaTracker delta) {
        var mc=Minecraft.getInstance();
        if(!enabled() || mc.player==null || mc.gui.screen()!=null || !SkyblockContext.onSkyblock(mc)) return;
        var island=LocationAPI.INSTANCE.getIsland();
        if(UnsClient.STATS.flag("vanquisherOnlyCrimson",true) && (island==null || !island.name().equals("CRIMSON_ISLE"))) return;
        draw(g,bounds(g.guiWidth(),g.guiHeight()),false);
    }
    static void renderPreview(GuiGraphicsExtractor g,HudLayout.Bounds b) {draw(g,b,true);}
    private static void draw(GuiGraphicsExtractor g,HudLayout.Bounds b,boolean preview) {
        HudStyle.use(MODULE);Ui.theme(UnsClient.STATS.option("uiTheme",Ui.DEFAULT_THEME,Ui.THEMES.length));
        var p=preview?new VanquisherPityRules.Progress(480,true):progress;
        var pose=g.pose();pose.pushMatrix();pose.translate(b.x(),b.y());pose.scale(b.width()/(float)WIDTH,b.height()/(float)HEIGHT);
        if(UnsClient.STATS.flag("vanquisherBackground",true)) HudStyle.graphicsFrame(g,0,0,WIDTH,HEIGHT);
        var font=Minecraft.getInstance().font;
        HudFont.draw(g,font,HudFont.bold("VANQUISHER PITY"),10,8,Ui.ACCENT,false);
        String kills=p==null?"Open /pity to sync":(p.exact()?"":"~")+Math.round(p.kills())+" / 750 kills";
        HudFont.draw(g,font,HudFont.text(kills),10,25,Ui.TEXT,false);
        String remaining=p==null?"Or enable the Pity tab widget":p.remaining()==0?"Next eligible kill guaranteed":(p.exact()?"":"~")+p.remaining()+" kills until pity";
        HudFont.draw(g,font,HudFont.text(remaining),10,39,p==null?Ui.MUTED:Ui.OK,false);
        if(UnsClient.STATS.flag("vanquisherProgressBar",true)) {g.fill(10,54,WIDTH-10,58,0x55333333);if(p!=null)g.fill(10,54,10+(int)((WIDTH-20)*p.fraction()),58,Ui.ACCENT);}
        HudFont.draw(g,font,HudFont.text(p==null?"Server data required":!preview&&!fresh?"Last synced · open /pity to refresh":p.exact()?"Server pity counter":"Estimated from server percentage"),10,65,Ui.MUTED,false);
        pose.popMatrix();
    }
    private VanquisherTracker() {}
}
