package dev.uns.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import tech.thatgravyboat.skyblockapi.api.location.LocationAPI;
import tech.thatgravyboat.skyblockapi.api.location.SkyBlockIsland;
import tech.thatgravyboat.skyblockapi.api.profile.PetsAPI;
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
    private static final Pattern VITALITY_STATUS=Pattern.compile("(?<value>[\\d,]+)/(?<max>[\\d,]+)[\\uE028♨]");
    private static final Pattern DEFENCE_STATUS=Pattern.compile("(?<value>[\\d,]+)[❈\\uE008](?: Defen[sc]e)?");
    private static final Pattern FORMATTING=Pattern.compile("§.|[\\u200B-\\u200F\\uFEFF]");
    private static final Pattern SECTIONS=Pattern.compile("[^ ](?:.*?)(?= {2,}|$)");
    private static net.minecraft.client.multiplayer.ClientLevel world;
    private static int health,maxHealth,absorption,mana,maxMana;
    private static int vitality,maxVitality,vitalityTick,vitalityRegen,defence=-1,speed,maxSpeed;
    private static final EquipmentSlot[] ARMOR={EquipmentSlot.HEAD,EquipmentSlot.CHEST,EquipmentSlot.LEGS,EquipmentSlot.FEET};
    private static String lastActionBar="";
    private static long lastActionBarAt;
    private static int ticks,lastManaTick,lastManaValue,manaPerSecond;
    private static boolean skyblock;
    private VisualFeatures() {}
    private static void syncWorld(Minecraft client) {
        if(world==client.level) return;
        world=client.level;
        health=maxHealth=absorption=mana=maxMana=0;
        vitality=maxVitality=vitalityTick=vitalityRegen=speed=maxSpeed=0;
        defence=-1;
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
        if(UnsClient.STATS.flag("bars",false)) {
            var player=client.player;
            speed=Math.round(player.getSpeed()*1000f/(player.isSprinting()?1.3f:1f));
            if(maxSpeed==0 || ticks%10==0) maxSpeed=speedLimit(player);
        }
    }
    private static int speedLimit(LocalPlayer player) {
        String pet=Objects.toString(PetsAPI.INSTANCE.getPet(),"").toUpperCase(Locale.ROOT).replace(' ','_');
        if(pet.contains("SNAIL")) return 100;
        if(pet.contains("BLACK_CAT") || (LocationAPI.INSTANCE.getIsland()==SkyBlockIsland.GARDEN
            && player.getMainHandItem().getHoverName().getString().contains("Cactus Knife"))) return 500;
        for(var slot:ARMOR) {
            var name=player.getItemBySlot(slot).getHoverName().getString();
            if(slot==EquipmentSlot.HEAD && name.contains("Racing Helmet")) return 500;
            if(!name.contains("Young Dragon")) return 400;
        }
        return 500;
    }
    static void refreshStats() {
        var api=tech.thatgravyboat.skyblockapi.api.profile.StatsAPI.INSTANCE;
        if(api.getMaxHealth()>0) {maxHealth=api.getMaxHealth();health=Math.min(api.getHealth(),maxHealth);}
        if(defence<0 && api.getDefense()>0) defenceUpdate(api.getDefense());
        if(maxVitality==0 && api.getVitality()>0) vitalityUpdate(api.getVitality(),api.getMaxVitality());
        if(api.getMaxMana()>0) updateMana(api.getMana(),api.getMaxMana(),api.getOverflowMana());
    }
    static void healthUpdate(int current,int max) {
        if(max>0) {maxHealth=max;health=Math.min(current,max);}
    }
    static void manaUpdate(int current,int max) {
        if(max>0) updateMana(current,max,0);
    }
    static void defenceUpdate(int value) {
        if(value>=0) defence=value;
    }
    static void vitalityUpdate(int value,int max) {
        if(value<0 || max<=0) return;
        if(max!=maxVitality) vitalityRegen=0;
        else if(value>vitality && value<max) vitalityRegen=value-vitality;
        vitality=value;
        maxVitality=max;
        vitalityTick=ticks;
    }
    private static int displayedVitality() {
        return Math.min(maxVitality,vitality+vitalityRegen*((ticks-vitalityTick)/20));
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
        if(client.player==null || !SkyblockContext.onSkyblock(client)) return;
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
            var v=VITALITY_STATUS.matcher(part);
            if(v.matches()) {
                vitalityUpdate(number(v.group("value")),number(v.group("max")));
                continue;
            }
            var d=DEFENCE_STATUS.matcher(part);
            if(d.matches()) {
                defenceUpdate(number(d.group("value")));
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
                || (LocationAPI.INSTANCE.getIsland()!=SkyBlockIsland.THE_RIFT
                    && (DEFENCE_STATUS.matcher(part).matches() || VITALITY_STATUS.matcher(part).matches()))) {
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
    enum Bar {
        HEALTH(3,"Health","health",2), MANA(4,"Mana","intelligence",4),
        VITALITY(18,"Vitality","vitality",2), SPEED(19,"Speed","speed",6), DEFENCE(20,"Defence","defense",6);

        final int slot,defaultColor,width;
        final String label,icon,key;
        Bar(int slot,String label,String icon,int defaultColor) {
            this.slot=slot;this.label=label;this.icon=icon;this.defaultColor=defaultColor;
            key=label.toLowerCase(Locale.ROOT)+"Color";
            width=slot==3 || slot==4?91:48;
        }
        HudLayout.Bounds bounds(int w,int h) {return HudLayout.bounds(slot,w,h,width,15);}
    }
    static final Bar[] BARS=Bar.values();
    static Bar status(int slot) {
        for(Bar bar:BARS) if(bar.slot==slot) return bar;
        throw new IllegalArgumentException("Unknown status slot "+slot);
    }
    static void renderBars(GuiGraphicsExtractor g,net.minecraft.client.DeltaTracker delta) {
        if(!bars()) return;
        Ui.theme(UnsClient.STATS.option("uiTheme",Ui.DEFAULT_THEME,Ui.THEMES.length));
        boolean rift=LocationAPI.INSTANCE.getIsland()==SkyBlockIsland.THE_RIFT;
        for(Bar bar:BARS) {
            if(rift && (bar==Bar.DEFENCE || bar==Bar.VITALITY)) continue;
            drawStatus(g,bar.bounds(g.guiWidth(),g.guiHeight()),bar,false);
        }
    }
    static void drawStatus(GuiGraphicsExtractor g,HudLayout.Bounds b,Bar type,boolean preview) {
        HudStyle.use(13);
        int value,max,shield=0;
        boolean estimated=false;
        switch(type) {
            case HEALTH -> {
                value=health;max=maxHealth;shield=absorption;
                var player=Minecraft.getInstance().player;
                if(max<=0 && preview) {value=2387;max=3000;shield=360;}
                else if(max<=0 && player!=null) {
                    value=Math.round(player.getHealth());max=Math.round(player.getMaxHealth());
                    shield=Math.round(player.getAbsorptionAmount());
                }
            }
            case MANA -> {
                value=displayedMana();max=maxMana;
                estimated=max>0 && ticks-lastManaTick>30;
                if(max<=0 && preview) {value=1610;max=3000;}
            }
            case VITALITY -> {
                value=displayedVitality();max=maxVitality;
                estimated=max>0 && ticks-vitalityTick>30;
                if(max<=0 && preview) {value=85;max=100;}
            }
            case SPEED -> {
                value=speed;max=maxSpeed;
                if(max<=0 && preview) {value=250;max=400;}
            }
            case DEFENCE -> {
                value=defence<0 && preview?728:defence;
                max=value<0?0:value+100; // Damage reduction is defence / (defence + 100).
            }
            default -> throw new AssertionError(type);
        }
        var pose=g.pose();pose.pushMatrix();pose.translate(b.x(),b.y());pose.scale(b.width()/(float)type.width,b.height()/15f);
        int tint=color(UnsClient.STATS.option(type.key,type.defaultColor,PALETTE.length));
        bar(g,value,max,shield,type.icon,estimated,tint,type.width-11);
        pose.popMatrix();
    }
    // Skyblocker-style sprite geometry. Sprite artwork is distributed under LGPL-3.0.
    private static void bar(GuiGraphicsExtractor g,int value,int max,int shield,String name,boolean estimated,int color,int width) {
        var pipeline=net.minecraft.client.renderer.RenderPipelines.GUI_TEXTURED;
        var player=Minecraft.getInstance().player;
        if(name.equals("health") && player!=null) {
            if(player.hasEffect(net.minecraft.world.effect.MobEffects.WITHER)) {
                name="health_wither";color=0xff555555;
            } else if(player.hasEffect(net.minecraft.world.effect.MobEffects.POISON)) {
                name="health_poison";color=0xff80a52b;
            }
        }
        g.blitSprite(pipeline,net.minecraft.resources.Identifier.fromNamespaceAndPath("uns","bars/icons/"+name),0,3,9,9);
        g.blitSprite(pipeline,net.minecraft.resources.Identifier.fromNamespaceAndPath("uns","bars/bar_back"),10,4,width,7);
        int fill=max<=0?0:(int)((width-2)*Math.max(0,Math.min(1,value/(double)max)));
        if(fill>0) g.blitSprite(pipeline,net.minecraft.resources.Identifier.fromNamespaceAndPath("uns","bars/bar_fill"),11,5,fill,5,color);
        if(shield>0 && max>0) {
            int orange=Math.clamp(Math.round((width-2f)*shield/max),1,width-2);
            g.blitSprite(pipeline,net.minecraft.resources.Identifier.fromNamespaceAndPath("uns","bars/bar_fill"),11,5,orange,5,0xffffa326);
        }
        String label=max<=0?"—":(estimated?"~":"")+String.format(java.util.Locale.ROOT,"%,d",(long)value+shield);
        int textColor=color==0xffff0000?0xffff5555:color==0xff00ffff?0xff55ffff:color;
        if(textColor==0xffffffff) textColor=0xffb9b9b9;
        HudFont.center(g,HudFont.text(label),10+width/2,0,textColor,true);
    }
}
