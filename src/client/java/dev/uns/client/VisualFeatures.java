package dev.uns.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import java.util.regex.Pattern;
import java.util.*;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;

public final class VisualFeatures {
    public static final int[] PALETTE={0xff53cbb7,0xffffb65c,0xffff0000,Ui.THEMES[Ui.DEFAULT_THEME][1],
        0xff00ffff,0xff80db75,0xffffffff,Ui.THEMES[Ui.DEFAULT_THEME][0],0xffff78d4};
    /** The former default pink slot follows the current client theme; pink remains available separately. */
    static int color(int index) {
        if(index==7) return Ui.THEMES[UnsClient.STATS.option("uiTheme",Ui.DEFAULT_THEME,Ui.THEMES.length)][0];
        return PALETTE[Math.clamp(index,0,PALETTE.length-1)];
    }
    // Same action-bar resource formats and per-tick refresh flow as Skyblocker's StatusBarTracker.
    private static final Pattern HEALTH_STATUS=Pattern.compile("(?<health>[\\d,]+)/(?<max>[\\d,]+)[❤\\uE010](?<healing>\\+([\\d,]+)[▁-▆])?");
    private static final Pattern MANA_STATUS=Pattern.compile("(?<mana>[\\d,]+)/(?<max>[\\d,]+)[✎\\uE003] ?(?:Mana|(?<overflow>[\\d,]+)[ʬ\\uE017])?");
    private static final Pattern FORMATTING=Pattern.compile("§.|[\\u200B-\\u200F\\uFEFF]");
    private static final Pattern SECTIONS=Pattern.compile("[^ ](?:.*?)(?= {2,}|$)");
    private static net.minecraft.client.multiplayer.ClientLevel world;
    private static int health,maxHealth,absorption,mana,maxMana;
    private static String lastActionBar="";
    private static long lastActionBarAt;
    private static int ticks,lastManaTick,lastManaValue,manaPerSecond;
    private static boolean skyblock;
    private VisualFeatures() {}
    private static void syncWorld(Minecraft client) {
        if(world==client.level) return;
        world=client.level;
        health=maxHealth=absorption=mana=maxMana=0;
        lastActionBar="";
        lastActionBarAt=0;
        ticks=lastManaTick=lastManaValue=manaPerSecond=0;
        skyblock=false;
    }
    static void tick(Minecraft client) {
        syncWorld(client);
        skyblock=SkyblockContext.onSkyblock(client);
        if(!skyblock || client.player==null) return;
        ticks++;
        if(ticks%20==0) refreshStats();
    }
    static void refreshStats() {
        var api=tech.thatgravyboat.skyblockapi.api.profile.StatsAPI.INSTANCE;
        if(api.getMaxHealth()>0) {maxHealth=api.getMaxHealth();health=Math.min(api.getHealth(),maxHealth);}
        if(api.getMaxMana()>0) updateMana(api.getMana(),api.getMaxMana(),api.getOverflowMana());
    }
    static void healthUpdate(int current,int max) {
        if(max>0) {maxHealth=max;health=Math.min(current,max);}
    }
    static void manaUpdate(int current,int max) {
        if(max>0) updateMana(current,max,0);
    }
    public static boolean hideParticles() {return skyblock && !UnsClient.STATS.flag("particles",false);}
    private static int number(String s) {
        try {return Integer.parseInt(s.replace(",",""));} catch(NumberFormatException ex) {return -1;}
    }
    private static String clean(String text) {
        return FORMATTING.matcher(text).replaceAll("").replace('\u00a0',' ').replace('\u202f',' ');
    }
    public static void actionBar(String text) {
        var client=Minecraft.getInstance();
        if(client.player==null || text.indexOf('/')<0 || !SkyblockContext.onSkyblock(client)) return;
        syncWorld(client);
        long now=System.currentTimeMillis();
        if(text.equals(lastActionBar) && lastActionBarAt+337>now) return;
        lastActionBar=text;
        lastActionBarAt=now;
        String plain=clean(text);
        var sections=SECTIONS.matcher(plain);
        while(sections.find()) {
            String part=sections.group();
            var h=HEALTH_STATUS.matcher(part);
            if(h.matches()) {
                int value=number(h.group("health")),max=number(h.group("max"));
                if(value>=0&&max>0) {
                    float playerMax=Math.max(1f,client.player.getMaxHealth());
                    absorption=Math.max(0,value-(int)(client.player.getHealth()*max/playerMax));
                    maxHealth=max;
                    health=Math.min(value,max);
                }
                continue;
            }
            var m=MANA_STATUS.matcher(part);
            if(m.matches()) {
                int value=number(m.group("mana")),max=number(m.group("max"));
                int overflow=m.group("overflow")==null?0:number(m.group("overflow"));
                if(value>=0&&max>0) updateMana(value,max,Math.max(0,overflow));
            }
        }
    }
    private static void updateMana(int value,int max,int overflow) {
        int elapsed=ticks-lastManaTick;
        if(max!=maxMana) manaPerSecond=0;
        else if(value>lastManaValue && value<max && elapsed>0)
            manaPerSecond=Math.max(value-lastManaValue,0);
        if(value!=lastManaValue || max!=maxMana) lastManaTick=ticks;
        lastManaValue=value;
        mana=value;
        maxMana=max;
    }
    private static int displayedMana() { return mana; }
    public static Component filterActionBar(Component message) {
        if(!bars()) return message;
        String plain=message.getString();
        boolean[] remove=new boolean[plain.length()];
        var sections=SECTIONS.matcher(plain);
        while(sections.find()) {
            String part=clean(sections.group());
            if(HEALTH_STATUS.matcher(part).matches() || MANA_STATUS.matcher(part).matches()
                || part.matches(".*[❈\\uE008].*")) {
                int end=sections.end();
                while(end<plain.length() && plain.charAt(end)==' ') end++;
                Arrays.fill(remove,sections.start(),end,true);
            }
        }
        var result=Component.empty();
        int[] offset={0};
        message.visit((style,part)->{
            int start=offset[0];offset[0]+=part.length();
            int run=0;
            while(run<part.length()) {
                while(run<part.length() && remove[start+run]) run++;
                int end=run;
                while(end<part.length() && !remove[start+end]) end++;
                if(end>run) result.append(Component.literal(part.substring(run,end)).setStyle(style));
                run=end;
            }
            return Optional.empty();
        },Style.EMPTY);
        return result;
    }
    public static boolean bars() {
        return skyblock && UnsClient.STATS.flag("bars",false) && Minecraft.getInstance().player!=null;
    }
    static void renderBars(GuiGraphicsExtractor g,net.minecraft.client.DeltaTracker delta) {
        if(!bars()) return;
        Ui.theme(UnsClient.STATS.option("uiTheme",Ui.DEFAULT_THEME,Ui.THEMES.length));
        for(int i=3;i<5;i++) {
            var b=HudLayout.bounds(i,g.guiWidth(),g.guiHeight(),91,15);
            drawStatus(g,b,i,false);
        }
    }
    static void drawStatus(GuiGraphicsExtractor g,HudLayout.Bounds b,int index,boolean preview) {
        HudStyle.use(13);
        boolean hp=index==3;
        boolean sample=preview && (hp?maxHealth:maxMana)==0;
        int value=hp?health:displayedMana(), max=hp?maxHealth:maxMana;
        var player=Minecraft.getInstance().player;
        if(!sample && hp && max<=0 && player!=null) {
            value=Math.round(player.getHealth());
            max=Math.round(player.getMaxHealth());
        }
        var pose=g.pose();pose.pushMatrix();pose.translate(b.x(),b.y());pose.scale(b.width()/91f,b.height()/15f);
        int shield=hp?(sample?360:absorption):0;
        if(hp && maxHealth<=0 && !sample && player!=null) shield=Math.round(player.getAbsorptionAmount());
        bar(g,sample?(hp?2387:1610):value,
            sample?3000:max,shield,hp?"❤":"✎",!hp && !sample && ticks-lastManaTick>30,
            color(UnsClient.STATS.option(hp?"healthColor":"manaColor",hp?2:4,PALETTE.length)));
        pose.popMatrix();
    }
    // Skyblocker-style sprite geometry. Sprite artwork is distributed under LGPL-3.0.
    private static void bar(GuiGraphicsExtractor g,int value,int max,int shield,String icon,boolean estimated,int color) {
        var pipeline=net.minecraft.client.renderer.RenderPipelines.GUI_TEXTURED;
        String name=icon.equals("❤")?"health":"intelligence";
        var player=Minecraft.getInstance().player;
        if(name.equals("health") && player!=null) {
            if(player.hasEffect(net.minecraft.world.effect.MobEffects.WITHER)) {
                name="health_wither";color=0xff555555;
            } else if(player.hasEffect(net.minecraft.world.effect.MobEffects.POISON)) {
                name="health_poison";color=0xff80a52b;
            }
        }
        g.blitSprite(pipeline,net.minecraft.resources.Identifier.fromNamespaceAndPath("uns","bars/icons/"+name),0,3,9,9);
        g.blitSprite(pipeline,net.minecraft.resources.Identifier.fromNamespaceAndPath("uns","bars/bar_back"),10,4,80,7);
        int fill=max<=0?0:(int)(78*Math.max(0,Math.min(1,value/(double)max)));
        if(fill>0) g.blitSprite(pipeline,net.minecraft.resources.Identifier.fromNamespaceAndPath("uns","bars/bar_fill"),11,5,fill,5,color);
        if(shield>0 && max>0) {
            int orange=Math.clamp(Math.round(78f*shield/max),1,78);
            g.blitSprite(pipeline,net.minecraft.resources.Identifier.fromNamespaceAndPath("uns","bars/bar_fill"),11,5,orange,5,0xffffa326);
        }
        String label=max<=0?"—":(estimated?"~":"")+String.format(java.util.Locale.ROOT,"%,d",(long)value+shield);
        int textColor=color==0xffff0000?0xffff5555:color==0xff00ffff?0xff55ffff:color;
        HudFont.center(g,HudFont.text(label),50,0,textColor,true);
    }
}
