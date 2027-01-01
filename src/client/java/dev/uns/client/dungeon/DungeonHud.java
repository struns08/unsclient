package dev.uns.client.dungeon;

import dev.uns.client.HudLayout;
import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

import static dev.uns.client.DungeonTools.*;
import static dev.uns.client.dungeon.DungeonManager.*;
import static dev.uns.client.dungeon.DungeonRun.*;

public final class DungeonHud {
    private static final int WIDTH=170;
    private DungeonHud() {}
    public static boolean enabled(int slot) {
        return switch(slot) {
            case 24 -> group(59) || group(70) || on("creationCooldown") || on("showUsedKismets");
            case 25 -> on("dungeonMap.enableMap");
            case 26 -> on("terminalHud.enableTerminalHud");
            case 27 -> on("dungeonInfo") && (!on("dungeonMap.enableMap") || number("infoPosition",0,3)!=0);
            default -> false;
        };
    }
    private static String clock(long ms) {
        long s=Math.max(0,ms/1000);
        return String.format(Locale.ROOT,"%d:%02d",s/60,s%60);
    }
    private static String timer(long until) {return String.format(Locale.ROOT,"%.1fs",Math.max(0,until-now())/1000d);}
    private static List<String> rows(int slot,boolean preview) {
        if(slot==25 || slot==27) return List.of();
        if(slot==26) return preview?List.of("Goldor   1/4","✓ Terminal #1","• Terminal #2","• Terminal #3","✓ Device","• Lever","• Gate"):terminals();
        if(preview) return List.of("F7   ·   4:12","Score   293   /   S","S+   6 secrets left","Crypts   4/5    Deaths   1","Mage 32    Milestone 3","Clear the Blood Room","Blood   1:31","Clear   2:58");
        var lines=new ArrayList<String>();
        if(active()) {
            if(on("dungeonScore.enableScoreHUD")) {
                String rank=score>=300?"S+":score>=270?"S":score>=230?"A":score>=160?"B":score>=100?"C":"D";
                lines.add((floor.isBlank()?"Catacombs":floor)+"   ·   "+clock(finished?splits.getOrDefault("End",0L):started==0?0:now()-started));
                lines.add("Score   "+(score<0?"…":score+"   /   "+rank)+"     Crypts   "+stats.crypts+"/5");
                int target=score>=270?300:270,need=stats.needed(floor,target);
                if(need>0 && !finished) lines.add((target==300?"S+":"S")+"   "+need+" more secrets");
                if(stats.totalRooms()>0) lines.add("Rooms   "+stats.rooms+"/"+stats.totalRooms()+"    Secrets   "+stats.secrets+
                    (stats.totalSecrets()>0?"/"+stats.totalSecrets():""));
            }
            if(on("deaths")) lines.add("Deaths   "+stats.deaths+(stats.spirit?"   ·  Spirit":""));
            if(on("milestones") && API.getDungeonClass()!=null) lines.add(API.getDungeonClass()+" "+API.getClassLevel()+"   ·   Milestone "+API.getMilestone());
            if(on("copilot")) lines.add(objective());
            if(on("splits")) splits.forEach((k,t)->lines.add(k+"   "+clock(t)));
            if(on("playerSecretsTracker")) DungeonSecrets.contributions.forEach((n,v)->lines.add(n+"   "+v+" observed"));
            if(on("bloodCampTimer") && bloodOpen>0 && !stats.blood && !finished)
                lines.add(move>0?"Blood moves in   "+timer(move):"Blood   "+clock(now()-bloodOpen));
            if(on("theProfessor.fireFreezeStaffTimer") && freeze>0) lines.add("Fire Freeze   "+String.format(Locale.ROOT,"%.2fs",freeze/1000d));
            lines.addAll(DungeonMobs.guardians);
            if(on("showUsedKismets") && DungeonMenus.used>0) lines.add("Kismets used   "+DungeonMenus.used);
        }
        if(on("creationCooldown") && creation>now() && (active()? !on("entranceOnly") || API.getRoomId()==null ||
            "102,66".equals(API.getRoomId()):hub || on("showOutside"))) lines.add("New instance   "+timer(creation));
        return lines;
    }
    private static boolean attached() {
        if(!on("dungeonInfo") || !on("dungeonMap.enableMap")) return false;
        int mode=number("infoPosition",0,3);
        return mode==0 || mode==2 && !isInBoss();
    }
    private static void info(GuiGraphicsExtractor g,boolean preview) {
        g.fill(0,0,128,24,DungeonMap.background("infoBackground",0xff111620));
        String line1="Secrets 24 · 11 left / 35   Crypts 4/28",line2="S+ 30   Deaths -2   Score 287   Mimic ✓";
        if(!preview) {
            int scanned=0,crypts=0;
            var map=DungeonMap.layout;
            if(map!=null) for(var tile:map.cells) if(tile.leader==tile && DungeonMap.inside(tile)) {
                scanned+=tile.total();crypts+=tile.crypts();
            }
            boolean full=map!=null && map.complete();
            int total=stats.totalSecrets();
            boolean exact=total>0 || full;
            if(total==0) total=Math.max(stats.secrets,scanned);
            int min=exact?stats.minimum(floor,total):-1;
            String remaining=exact?Math.max(0,total-stats.secrets)+" left":"? left";
            line1="Secrets "+stats.secrets+" · "+remaining+" / "+total+(exact?"":"+")+"   Crypts "+stats.crypts+
                (on("showTotalCrypts")?"/"+crypts+(full?"":"+"):"");
            line2="S+ "+(min<0?"—":min)+"   Deaths "+(-stats.deathPenalty())+"   Score "+(score<0?"…":score)+(stats.paul?"★":"")+
                (floor.endsWith("6") || floor7()?"   Mimic "+(stats.mimic?"✓":"✗"):"");
        }
        DungeonMap.label(g,line1,64,4,122,0xffe0f4ff,.66f);
        DungeonMap.label(g,line2,64,14,122,score>=300?0xff8ef5a4:0xffffd080,.66f);
    }
    private static HudLayout.Bounds measure(int slot,int w,int h,int n) {
        int size=64+number("mapSize",64,177);
        if(slot==27) return HudLayout.bounds(slot,w,h,160,30);
        return slot==25?HudLayout.bounds(slot,w,h,size,attached()?Math.round(size*152f/128):size):HudLayout.bounds(slot,w,h,WIDTH,9+11*n);
    }
    public static HudLayout.Bounds previewBounds(int slot,int w,int h) {return measure(slot,w,h,rows(slot,true).size());}
    public static void preview(GuiGraphicsExtractor g,HudLayout.Bounds b,int slot) {draw(g,b,slot,rows(slot,true),true);}
    static void draw(GuiGraphicsExtractor g) {
        var screen=Minecraft.getInstance().gui.screen();
        boolean menu=screen!=null;
        boolean mapAllowed=screen==null||screen instanceof net.minecraft.client.gui.screens.ChatScreen
            ||screen instanceof net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?> && !DungeonMenus.largeLeap(screen);
        for(int i=24;i<=27;i++) {
            if(menu && (i!=25&&i!=27 || !mapAllowed))continue;
            if(!enabled(i)) continue;
            if((i==25 || i==27) && (!active() || finished && !on("dungeonMap.showScoreMap"))) continue;
            if(i==25 && (!DungeonMap.available() || isInBoss() && on("hideInBoss"))) continue;
            if(i==27 && attached()) continue;
            var lines=rows(i,false);
            if(i!=25 && i!=27 && lines.isEmpty()) continue;
            draw(g,measure(i,g.guiWidth(),g.guiHeight(),lines.size()),i,lines,false);
        }
    }
    private static void draw(GuiGraphicsExtractor g,HudLayout.Bounds b,int slot,List<String> lines,boolean preview) {
        var font=Minecraft.getInstance().font;
        var pose=g.pose();pose.pushMatrix();pose.translate(b.x(),b.y());
        if(slot==25) {
            boolean below=attached();
            pose.scale(b.width()/128f,b.height()/(below?152f:128f));
            DungeonMap.draw(g,preview);
            if(below) {pose.translate(0,128);info(g,preview);}
        } else if(slot==27) {
            pose.scale(b.width()/128f,b.height()/24f);
            info(g,preview);
        } else {
            int h=9+11*lines.size();
            pose.scale(b.width()/(float)WIDTH,b.height()/(float)h);
            g.fill(0,0,WIDTH,h,0xb8111520);
            g.fill(0,0,2,h,0xff6fdcca);
            int y=5;
            for(String line:lines) {
                int tint=line.startsWith("✓")?0xff73e4a2:line.startsWith("•")?0xffffc955:y==5?0xff80ebda:0xffe5eaf2;
                g.text(font,font.plainSubstrByWidth(line,WIDTH-10),6,y,tint,true);
                y+=11;
            }
        }
        pose.popMatrix();
    }
}
