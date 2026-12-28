package dev.uns.client;

import dev.uns.client.kuudra.*;
import dev.uns.client.kuudra.KuudraCompat.*;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import tech.thatgravyboat.skyblockapi.api.location.LocationAPI;

/** UNS module and HUD facade for the NoFrills Kuudra port. */
public final class KuudraTools {
    public static final int MODULE=83,FRESH_SLOT=29,HEALTH_SLOT=30;
    private static final List<Feature> FEATURES=List.of(KuudraHitbox.instance,SupplyHighlight.instance,
        DropOffHighlight.instance,BuildPileHighlight.instance,PreMessage.instance,CratePriority.instance,
        FreshTimer.instance,ShopCleaner.instance,KuudraChestValue.instance,VesuviusSolver.instance);
    public static List<Feature> features() {return FEATURES;}
    public static boolean enabled() {return UnsClient.STATS.flag("kuudra",false);}
    public static boolean flag(String key,boolean initial) {return UnsClient.STATS.flag("kuudra."+key,initial);}
    public static void reset() {
        for(var feature:FEATURES) feature.set(false);
        for(var setting:KuudraCompat.SETTINGS) setting.reset();
        for(var setting:KuudraCompat.SETTINGS) if(setting instanceof SettingColor) UnsClient.STATS.setOption(setting.key+".palette",0);
        for(String key:List.of("showHealth","showDps","freshHud","background","marketPrices")) UnsClient.STATS.setFlag("kuudra."+key,false);
        KuudraRuntime.reset();
    }
    public static boolean inKuudra() {
        var mc=Minecraft.getInstance();
        if(mc.player==null || !SkyblockContext.onSkyblock(mc)) return false;
        var island=LocationAPI.INSTANCE.getIsland();
        return island!=null && island.name().contains("KUUDRA") || SkyblockContext.area(mc).equals("Kuudra's Hollow");
    }
    public static boolean inSkyblock() {return SkyblockContext.onSkyblock(Minecraft.getInstance());}
    public static boolean inLootArea() {
        var mc=Minecraft.getInstance();if(mc.player==null || !SkyblockContext.onSkyblock(mc)) return false;
        var island=LocationAPI.INSTANCE.getIsland();
        if(island==null) return inKuudra();
        String name=island.name();return name.contains("KUUDRA") || name.equals("CRIMSON_ISLE") || name.equals("DUNGEON_HUB") || name.equals("THE_CATACOMBS");
    }
    public static boolean playerMessage(String raw) {return ActualGameChat.isPlayerMessage(raw);}
    public static boolean hudEnabled(int slot) {return enabled() && flag(slot==FRESH_SLOT?"freshHud":"showHealth",false);}
    public static HudLayout.Bounds bounds(int slot,int width,int height) {return HudLayout.bounds(slot,width,height,slot==FRESH_SLOT?190:300,30);}
    public static void render(GuiGraphicsExtractor g) {
        var mc=Minecraft.getInstance();if(!enabled() || !inKuudra() || mc.gui.hud.isHidden() || mc.gui.screen()!=null) return;
        if(hudEnabled(FRESH_SLOT) && !KuudraRuntime.freshText().isEmpty()) draw(g,bounds(FRESH_SLOT,g.guiWidth(),g.guiHeight()),FRESH_SLOT,KuudraRuntime.freshText());
        if(hudEnabled(HEALTH_SLOT) && !KuudraRuntime.healthText().isEmpty()) draw(g,bounds(HEALTH_SLOT,g.guiWidth(),g.guiHeight()),HEALTH_SLOT,KuudraRuntime.healthText());
    }
    public static void preview(GuiGraphicsExtractor g,HudLayout.Bounds bounds,int slot) {draw(g,bounds,slot,slot==FRESH_SLOT?"Fresh Tools: 8.5s":"Kuudra: 180.0M  (12.0M DPS)");}
    private static void draw(GuiGraphicsExtractor g,HudLayout.Bounds b,int slot,String text) {
        HudStyle.use(MODULE);Ui.theme(UnsClient.STATS.option("uiTheme",Ui.DEFAULT_THEME,Ui.THEMES.length));
        int width=slot==FRESH_SLOT?190:300;
        var pose=g.pose();pose.pushMatrix();pose.translate(b.x(),b.y());pose.scale(b.width()/(float)width,b.height()/30f);
        try {
            if(flag("background",false)) HudStyle.graphicsFrame(g,0,0,width,30);
            if(slot==FRESH_SLOT) HudFont.draw(g,Minecraft.getInstance().font,HudFont.fit(text,width-16),8,10,0xff55ffff,false);
            else {
                int split=text.indexOf("  (");
                String value=split<0?text.substring("Kuudra: ".length()):text.substring("Kuudra: ".length(),split);
                var label=net.minecraft.network.chat.Component.literal("Kuudra: ").append(net.minecraft.network.chat.Component.literal(value).withColor(KuudraRuntime.healthColor()));
                if(split>=0) label.append(net.minecraft.network.chat.Component.literal(text.substring(split)).withColor(0xffaaaaaa));
                HudFont.draw(g,Minecraft.getInstance().font,HudFont.styled(label),8,10,0xffffffff,false);
            }
        }finally{pose.popMatrix();}
    }
    private KuudraTools() {}
}
