package dev.uns.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import java.util.regex.Pattern;
import java.util.*;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import tech.thatgravyboat.skyblockapi.api.profile.StatsAPI;

public final class VisualFeatures {
    public static final int[] PALETTE={0xff53cbb7,0xffffb65c,0xffff0000,Ui.THEMES[Ui.DEFAULT_THEME][1],
        0xff00ffff,0xff80db75,0xffffffff,Ui.THEMES[Ui.DEFAULT_THEME][0],0xffff78d4};
    /** The former default pink slot follows the current client theme; pink remains available separately. */
    static int color(int index) {
        if(index==7) return Ui.THEMES[UnsClient.STATS.option("uiTheme",Ui.DEFAULT_THEME,Ui.THEMES.length)][0];
        return PALETTE[Math.clamp(index,0,PALETTE.length-1)];
    }
    private static final String PAIR="(\\d[\\d,]*)\\s*/\\s*(\\d[\\d,]*)\\s*";
    private static final Pattern HEALTH=Pattern.compile(PAIR+"(?:[❤♥\\uE010]|(?i:Health\\b|HP\\b))");
    private static final Pattern MANA=Pattern.compile(PAIR+"(?:[✎✦\\uE003]|(?i:Mana\\b))");
    private static final Pattern FORMATTING=Pattern.compile("§.|[\\u200B-\\u200F\\uFEFF]");
    private static final Pattern SECTIONS=Pattern.compile("[^ ](?:.*?)(?= {2,}|$)");
    private static net.minecraft.client.multiplayer.ClientLevel world;
    private static int health,maxHealth,absorption,mana,maxMana;
    private static int pendingHealth=-1;
    private static float healthFraction,nativeAbsorption;
    private static final long REFRESH_NS=2_000_000_000L;
    private static long nextRefresh;
    private static long lastHealthUpdate,lastManaUpdate;
    private static int ticks,lastManaTick,lastManaChange,regenPerSecond;
    private static boolean skyblock;
    private VisualFeatures() {}
    private static void syncWorld(Minecraft client) {
        if(world==client.level) return;
        world=client.level;
        health=maxHealth=absorption=mana=maxMana=0;
        pendingHealth=-1;
        nativeAbsorption=healthFraction=0;
        nextRefresh=System.nanoTime()+REFRESH_NS;
        lastHealthUpdate=lastManaUpdate=0;
        ticks=lastManaTick=lastManaChange=regenPerSecond=0;
        skyblock=false;
    }
    static void tick(Minecraft client) {
        syncWorld(client);
        skyblock=SkyblockContext.onSkyblock(client);
        if(!skyblock || client.player==null) return;
        ticks++;
        long now=System.nanoTime();
        boolean refresh=now>=nextRefresh;
        if(refresh) {
            nextRefresh=now+REFRESH_NS;
            refreshStats();
        }
        float vanillaMax=Math.max(1f,client.player.getMaxHealth());
        float fraction=Math.clamp(client.player.getHealth()/vanillaMax,0f,1f);
        float shield=client.player.getAbsorptionAmount();
        int normal=Math.round(fraction*maxHealth);
        if(pendingHealth>=0) {
            // Hypixel reports total HP. The normal hearts give the unshielded portion.
            // Resolve both at tick end so packets received together use the same health.
            absorption=Math.max(0,pendingHealth-normal);
            if(absorption==1 && pendingHealth<=maxHealth && shield==0) absorption=0;
            health=pendingHealth-absorption;
            pendingHealth=-1;
        } else if(maxHealth>0) {
            if(fraction!=healthFraction || refresh) health=normal;
            if(shield!=nativeAbsorption) absorption=Math.round(shield*maxHealth/vanillaMax);
        }
        if(fraction==0) absorption=0;
        nativeAbsorption=shield;
        healthFraction=fraction;
    }
    private static void refreshStats() {
        // Re-read both widgets every two seconds. A recent packet takes precedence
        // over an API snapshot which may still be catching up.
        var stats=StatsAPI.INSTANCE;
        int h=stats.getHealth(),hm=stats.getMaxHealth(),m=stats.getMana(),mm=stats.getMaxMana();
        long now=System.nanoTime();
        if(now-lastHealthUpdate>=REFRESH_NS && h>=0 && hm>0 && (h>0 || hm!=100)) {
            pendingHealth=h;
            maxHealth=hm;
        }
        if(now-lastManaUpdate>=REFRESH_NS && m>=0 && mm>0 && (m>0 || mm!=100)) {
            if(m!=mana || mm!=maxMana) updateMana(m,mm);
        }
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
        if(client.player==null || text.indexOf('/')<0) return;
        // The first status packet can precede the sidebar on an island change.
        syncWorld(client);
        String plain=clean(text);
        var h=HEALTH.matcher(plain);
        if(h.find()) {
            int value=number(h.group(1)),max=number(h.group(2));
            healthUpdate(value,max);
        }
        var m=MANA.matcher(plain);
        if(m.find()) {
            int value=number(m.group(1)),max=number(m.group(2));
            manaUpdate(value,max);
        }
    }
    static void healthUpdate(int value,int max) {
        var client=Minecraft.getInstance();
        if(client.player==null || client.level==null || value<0 || max<=0) return;
        syncWorld(client);
        pendingHealth=value;
        maxHealth=max;
        lastHealthUpdate=System.nanoTime();
    }
    static void manaUpdate(int value,int max) {
        var client=Minecraft.getInstance();
        if(client.player==null || client.level==null || value<0 || max<=0) return;
        syncWorld(client);
        updateMana(value,max);
        lastManaUpdate=System.nanoTime();
    }
    private static void updateMana(int value,int max) {
        int elapsed=ticks-lastManaChange;
        if(max!=maxMana) regenPerSecond=0;
        else if(value>mana && value<max && elapsed>=10 && elapsed<=40)
            regenPerSecond=Math.round((value-mana)*20f/elapsed);
        if(value!=mana || max!=maxMana) lastManaChange=ticks;
        mana=value;
        maxMana=max;
        lastManaTick=ticks;
    }
    private static int displayedMana() {
        // Bridge short gaps when another status temporarily replaces the mana widget.
        // Leave a little room for packet jitter before showing an estimate.
        int seconds=(ticks-lastManaTick-5)/20;
        if(mana>=maxMana || seconds<=0) return mana;
        return (int)Math.min(maxMana,mana+(long)regenPerSecond*seconds);
    }
    public static Component filterActionBar(Component message) {
        if(!bars()) return message;
        String plain=message.getString();
        boolean[] remove=new boolean[plain.length()];
        var sections=SECTIONS.matcher(plain);
        while(sections.find()) {
            String part=clean(sections.group());
            if(HEALTH.matcher(part).find() || MANA.matcher(part).find() || part.matches(".*[❈\\uE008].*")) {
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
        if(!bars() || Minecraft.getInstance().gui.screen()!=null) return;
        Ui.theme(UnsClient.STATS.option("uiTheme",Ui.DEFAULT_THEME,Ui.THEMES.length));
        for(int i=3;i<5;i++) {
            var b=HudLayout.bounds(i,g.guiWidth(),g.guiHeight(),91,15);
            drawStatus(g,b,i,false);
        }
    }
    static void drawStatus(GuiGraphicsExtractor g,HudLayout.Bounds b,int index,boolean preview) {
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
            sample?3000:max,shield,hp?"❤":"✎",!hp && !sample && value!=mana,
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
