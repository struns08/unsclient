package dev.uns.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.monster.Creeper;
import java.util.regex.Pattern;
import java.util.*;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;

public final class VisualFeatures {
    public static final int[] PALETTE={0xff53cbb7,0xffffb65c,0xffff0000,0xffad8cff,0xff00ffff,0xff80db75,0xffffffff,0xffff78d4};
    private static final Pattern HEALTH=Pattern.compile("([\\d,]+)\\s*/\\s*([\\d,]+)\\s*[❤♥\\uE010]");
    private static final Pattern MANA=Pattern.compile("([\\d,]+)\\s*/\\s*([\\d,]+)\\s*[✎✦\\uE003]");
    private static int health,maxHealth,mana,maxMana;
    private static long seen;
    private static boolean skyblock,dwarven;
    private VisualFeatures() {}
    static void tick(Minecraft client) {
        skyblock=SkyblockContext.onSkyblock(client);
        dwarven=skyblock && (CommissionMarkers.inDwarven(client) || SkyblockContext.area(client).equals("The Mist"));
        if(!skyblock) {seen=0;health=maxHealth=mana=maxMana=0;}
    }
    public static boolean ghost(Entity entity) {
        if(!dwarven || !UnsClient.STATS.flag("ghosts",false) || !(entity instanceof Creeper) || !entity.isAlive()) return false;
        return true;
    }
    public static int ghostColor() {return PALETTE[UnsClient.STATS.option("ghostColor",0,PALETTE.length)];}
    public static boolean hideParticles() {return skyblock && !UnsClient.STATS.flag("particles",false);}
    private static int number(String s) {
        try {return Integer.parseInt(s.replace(",",""));} catch(NumberFormatException ex) {return 0;}
    }
    public static void actionBar(String text) {
        String clean=text.replaceAll("§.","");
        var h=HEALTH.matcher(clean);var m=MANA.matcher(clean);
        boolean hasHealth=h.find(),hasMana=m.find();
        if(!hasHealth && !hasMana) return;
        if(!skyblock && !SkyblockContext.onSkyblock(Minecraft.getInstance())) return;
        boolean found=false;
        if(hasHealth) {health=number(h.group(1));maxHealth=number(h.group(2));found=true;}
        if(hasMana) {mana=number(m.group(1));maxMana=number(m.group(2));found=true;}
        if(found) seen=System.currentTimeMillis();
    }
    static Component filterActionBar(Component message,boolean overlay) {
        if(!overlay) return message;
        actionBar(message.getString());
        if(!bars()) return message;
        String plain=message.getString();
        boolean[] remove=new boolean[plain.length()];
        var sections=Pattern.compile("[^ ](?:.*?)(?= {2,}|$)").matcher(plain);
        while(sections.find()) {
            String part=sections.group();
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
        for(int i=3;i<5;i++) {
            var b=HudLayout.bounds(i,g.guiWidth(),g.guiHeight(),91,15);
            drawStatus(g,b,i,false);
        }
    }
    static void drawStatus(GuiGraphicsExtractor g,HudLayout.Bounds b,int index,boolean preview) {
        boolean hp=index==3;
        boolean sample=preview && (hp?maxHealth:maxMana)==0;
        int value=hp?health:mana, max=hp?maxHealth:maxMana;
        var player=Minecraft.getInstance().player;
        if(!sample && hp && player!=null && player.getMaxHealth()>0) {
            if(max>0) value=Math.round(player.getHealth()*max/player.getMaxHealth());
            else {value=Math.round(player.getHealth());max=Math.round(player.getMaxHealth());}
        }
        var pose=g.pose();pose.pushMatrix();pose.translate(b.x(),b.y());pose.scale(b.width()/91f,b.height()/15f);
        bar(g,sample?(hp?2387:1610):value,
            sample?3000:max,hp?"❤":"✎",
            PALETTE[UnsClient.STATS.option(hp?"healthColor":"manaColor",hp?2:4,PALETTE.length)]);
        pose.popMatrix();
    }
    // Skyblocker-style sprite geometry. Sprite artwork is distributed under LGPL-3.0.
    private static void bar(GuiGraphicsExtractor g,int value,int max,String icon,int color) {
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
        var font=Minecraft.getInstance().font;
        String label=max<=0?"?":String.format(java.util.Locale.ROOT,"%,d",value);
        int tx=10+(80-font.width(label))/2;
        int textColor=color==0xffff0000?0xffff5555:color==0xff00ffff?0xff55ffff:color;
        g.text(font,label,tx,0,textColor,true);
    }
}
