package dev.uns.client;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import org.joml.Matrix4f;
import org.joml.Vector4f;
import java.util.*;
import java.util.regex.Pattern;

/** Local, screen-projected waypoints for active Dwarven Mines commissions. */
public final class CommissionMarkers {
    // Approximate landmarks, referenced from the public Skyblocker location data.
    private record Landmark(String name,double x,double y,double z) {}
    private record ActiveMarker(Landmark landmark,String commission) {}
    private static final List<Landmark> LANDMARKS=List.of(
        new Landmark("Lava Springs",60,197,-15),
        new Landmark("Cliffside Veins",40,128,40),
        new Landmark("Rampart's Quarry",-100,150,-20),
        new Landmark("Upper Mines",-130,174,-50),
        new Landmark("Royal Mines",130,154,30),
        new Landmark("Glacite Walker",0,128,150)
    );
    private static final Set<String> DWARVEN_AREAS=Set.of(
        "Dwarven Mines","Gates to the Mines","Lava Springs","Cliffside Veins","Rampart's Quarry","Upper Mines",
        "Royal Mines","Dwarven Village","Royal Palace","The Forge","Forge Basin","Goblin Burrows",
        "Far Reserve","Miner's Guild","Great Ice Wall","The Mist","Grand Library","The Lift",
        "The Stronghold","Palace Bridge","Barracks of Heroes","Divan's Gateway","Dwarven Tavern"
    );
    private static final Set<String> GLACITE_AREAS=Set.of("Glacite Tunnels","Great Glacite Lake","Dwarven Base Camp");
    private static final List<Landmark> GLACITE_LANDMARKS=List.of(
        new Landmark("Aquamarine",20,136,370),new Landmark("Aquamarine",-14,132,386),
        new Landmark("Aquamarine",6,137,411),new Landmark("Aquamarine",50,117,302),
        new Landmark("Onyx",4,127,307),new Landmark("Onyx",-3,139,434),
        new Landmark("Onyx",77,118,411),new Landmark("Onyx",-68,130,404),
        new Landmark("Peridot",66,144,284),new Landmark("Peridot",94,154,284),
        new Landmark("Peridot",-62,147,303),new Landmark("Peridot",-77,119,283),
        new Landmark("Peridot",87,122,394),new Landmark("Peridot",-73,122,456),
        new Landmark("Citrine",-86,143,261),new Landmark("Citrine",74,150,327),
        new Landmark("Citrine",63,137,343),new Landmark("Citrine",38,119,386),
        new Landmark("Citrine",55,150,400),new Landmark("Citrine",-45,127,415),
        new Landmark("Citrine",-60,144,424),new Landmark("Citrine",-54,132,410)
    );
    private static final Pattern LINE=Pattern.compile("^\\s*(.+?):\\s*(DONE|[0-9]+(?:\\.[0-9]+)?%)\\s*$");
    private static final Pattern COMMISSION_COMPLETE=Pattern.compile(
        "^([\\p{L}\\p{N}'’ -]+) Commission Complete! Visit the King to claim your rewards!$",Pattern.CASE_INSENSITIVE);
    private static List<ActiveMarker> active=List.of();
    private static List<String> lastLines=List.of();
    private static String lastArea="";
    private static int lastX=Integer.MIN_VALUE,lastY,lastZ;
    private static long lastScanAt;
    private static long lastGuiScanAt;
    private static boolean commissionMenuHadCompleted;
    private static void clear() {
        active=List.of();lastLines=List.of();lastArea="";lastX=Integer.MIN_VALUE;lastScanAt=0;
    }
    static boolean inDwarven(Minecraft client) { return DWARVEN_AREAS.contains(SkyblockContext.area(client)); }
    static boolean inMiningArea(Minecraft client) {
        String area=SkyblockContext.area(client);
        return DWARVEN_AREAS.contains(area) || GLACITE_AREAS.contains(area) || MiningFeatures.inHollows(client);
    }
    public static void tick(Minecraft client) {
        if(client.player==null || client.gui.screen()==null) commissionMenuHadCompleted=false;
        if(!UnsClient.STATS.commissionMarkers || client.player==null) { clear(); return; }
        String area=SkyblockContext.area(client);
        List<Landmark> candidates=DWARVEN_AREAS.contains(area)?LANDMARKS:
            GLACITE_AREAS.contains(area)?GLACITE_LANDMARKS:List.of();
        if(candidates.isEmpty() || client.getConnection()==null) {clear();return;}
        if(!area.equals(lastArea)) {
            active=List.of();lastLines=List.of();lastX=Integer.MIN_VALUE;lastArea=area;lastScanAt=0;
        }
        long now=System.nanoTime();
        if(now-lastScanAt<100_000_000L) return;
        lastScanAt=now;
        List<String> lines=SkyblockContext.tabLines(client);
        int x=client.player.getBlockX(),y=client.player.getBlockY(),z=client.player.getBlockZ();
        // Watch each client tick, but only rebuild when a relevant input changes.
        if(x==lastX && y==lastY && z==lastZ && area.equals(lastArea) && lines.equals(lastLines)) return;
        lastX=x;lastY=y;lastZ=z;lastArea=area;lastLines=lines;
        if(lines.stream().noneMatch(s->s.toLowerCase(Locale.ROOT).startsWith("commissions"))) return;
        Map<Landmark,String> found=new LinkedHashMap<>();
        boolean inCommissions=false;
        for(String line:lines) {
            if(line.startsWith("Commissions")) {inCommissions=true;continue;}
            if(inCommissions && !line.startsWith(" ")) inCommissions=false;
            if(!inCommissions) continue;
            var match=LINE.matcher(line);
            if(!match.matches()) continue;
            if(match.group(2).equalsIgnoreCase("DONE")) continue;
            String name=match.group(1);
            String lower=name.toLowerCase(Locale.ROOT);
            String landmarkName=null;
            for(var landmark:candidates)
                if(lower.contains(landmark.name.toLowerCase(Locale.ROOT))) {landmarkName=landmark.name;break;}
            if(landmarkName==null) continue;
            for(var landmark:candidates) if(landmark.name.equals(landmarkName)) {
                found.putIfAbsent(landmark,name.strip());
            }
        }
        active=found.entrySet().stream().map(entry->new ActiveMarker(entry.getKey(),entry.getValue())).toList();
    }

    /** Refreshes tab commission data as soon as a commission/emissary menu opens. */
    public static void screenOpened(Minecraft client,net.minecraft.client.gui.screens.Screen screen) {
        if (!(screen instanceof net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?> container)) return;
        String title=container.getTitle().getString().toLowerCase(Locale.ROOT);
        if (!title.contains("commission") && !title.contains("emissary")) return;
        var slots=container.getMenu().slots;
        int count=Math.max(0,slots.size()-36);
        if(count==0 || slots.subList(0,count).stream().noneMatch(slot->slot.hasItem())) return;
        boolean completedInMenu=slots.subList(0,count).stream().anyMatch(slot->{
            var lore=slot.getItem().get(net.minecraft.core.component.DataComponents.LORE);
            return lore!=null && lore.lines().stream().map(line->line.getString().replaceAll("§.", ""))
                .anyMatch(line->line.toUpperCase(Locale.ROOT).contains("COMPLETED"));
        });
        if(completedInMenu) {
            if(!commissionMenuHadCompleted) {
                commissionMenuHadCompleted=true;
                MiningFeatures.commissionCompleted(null);
            }
        } else if(commissionMenuHadCompleted) {
            commissionMenuHadCompleted=false;
            MiningFeatures.commissionClaimed();
        }
        long now=System.nanoTime();
        if (now-lastGuiScanAt<100_000_000L) return;
        lastGuiScanAt=now;
        lastLines=List.of();
        lastX=Integer.MIN_VALUE;
        lastScanAt=0;
        tick(client);
    }

    /** Called only from Fabric's server GAME-message callback, never player chat. */
    static void chat(String raw) {
        if (raw==null) return;
        var match=COMMISSION_COMPLETE.matcher(raw.replaceAll("§.", "").strip());
        if(!match.matches()) return;
        Minecraft client=Minecraft.getInstance();
        if (client.player==null || !inDwarven(client)) return;
        MiningFeatures.commissionCompleted(match.group(1));
        CompletedCommission.trigger();
    }
    static void render(GuiGraphicsExtractor graphics,DeltaTracker delta) {
        var client=Minecraft.getInstance();
        if(!UnsClient.STATS.commissionMarkers || active.isEmpty() || client.level==null
            || client.player==null || client.gui.screen()!=null || !SkyblockContext.onSkyblock(client)) return;
        boolean showCommission=UnsClient.STATS.flag("commissionMarkerNames",false);
        boolean boxed=WaypointStyle.showBox();
        int color=VisualFeatures.color(UnsClient.STATS.option("commissionMarkerColor",7,VisualFeatures.PALETTE.length));
        for(var marker:active) {
            if(MiningFeatures.awaitingTab(marker.commission)) continue;
            Landmark point=marker.landmark;
            drawWaypoint(graphics,point.name,showCommission?marker.commission:null,point.x,point.y,point.z,color,boxed);
        }
    }
    static void drawWaypoint(GuiGraphicsExtractor graphics,String name,double mx,double my,double mz,int color) {
        drawWaypoint(graphics,name,null,mx,my,mz,color,true);
    }
    static void drawWaypoint(GuiGraphicsExtractor graphics,String name,double mx,double my,double mz,int color,boolean boxed) {
        drawWaypoint(graphics,name,null,mx,my,mz,color,boxed);
    }
    private static void drawWaypoint(GuiGraphicsExtractor graphics,String name,String secondary,
        double mx,double my,double mz,int color,boolean boxed) {
        var client=Minecraft.getInstance();
        if(client.level==null || client.player==null || client.gui.screen()!=null || !SkyblockContext.onSkyblock(client)) return;
        var camera=client.gameRenderer.mainCamera();
        var eye=camera.position();
        var projection=camera.getViewRotationProjectionMatrix(new Matrix4f());
        int w=graphics.guiWidth(),h=graphics.guiHeight();
            double dx=mx+.5-eye.x,dy=my+2-eye.y,dz=mz+.5-eye.z;
            double distance=Math.sqrt(dx*dx+dy*dy+dz*dz);
            if(distance>400 || distance<2) return;
            var clip=new Vector4f((float)dx,(float)dy,(float)dz,1).mul(projection);
            if(clip.w<=0) return;
            float nx=clip.x/clip.w,ny=clip.y/clip.w;
            if(nx<-.96f || nx>.96f || ny<-.9f || ny>.9f) return;
            int x=Math.round((nx+1)*w/2),y=Math.round((1-ny)*h/2);
            float alpha=WaypointStyle.alphaAt(distance), marker=WaypointStyle.scale(), label=WaypointStyle.textScale();
            int tint=withAlpha(color,alpha);
            var pose=graphics.pose();
            if(WaypointStyle.showBeam()) {
                var upper=new Vector4f((float)dx,(float)(dy+10),(float)dz,1).mul(projection);
                if(upper.w>0) {
                    float ux=(upper.x/upper.w+1)*w/2,uy=(1-upper.y/upper.w)*h/2;
                    float vx=ux-x,vy=uy-y,len=(float)Math.hypot(vx,vy);
                    if(len>1 && len<2*h) {
                        pose.pushMatrix();pose.translate(x,y);pose.rotate((float)Math.atan2(vy,vx));
                        int half=Math.max(1,Math.round(2*marker));
                        graphics.fill(0,-half,Math.round(len),half,withAlpha(color,alpha*.28f));
                        pose.popMatrix();
                    }
                }
            }
            pose.pushMatrix();pose.translate(x,y);pose.scale(marker,marker);
            if(boxed) {
                pose.rotate((float)Math.PI/4);
                graphics.fill(-6,-6,6,6,withAlpha(color,alpha*.22f));
                graphics.fill(-5,-5,5,5,withAlpha(0xff101426,alpha));
                graphics.fill(-4,-4,4,4,tint);
                graphics.fill(-2,-2,2,2,withAlpha(0xfff4f1ff,alpha));
            } else {
                circle(graphics,6,withAlpha(color,alpha*.22f));
                circle(graphics,5,withAlpha(0xff101426,alpha));
                circle(graphics,4,tint);
                circle(graphics,1,withAlpha(0xfff4f1ff,alpha));
            }
            pose.popMatrix();
            var range=HudFont.text(Math.round(distance)+"m");
            boolean showRange=WaypointStyle.showDistance();
            float labelMax=Math.max(50,Math.min(280,w/label-24));
            int rw=showRange?client.font.width(range):0;
            int padding=boxed?16:0;
            int available=Math.max(24,Math.round(labelMax)-padding);
            int nameLimit=Math.max(12,available-(showRange?rw+8:0));
            var shown=HudFont.fit(name,nameLimit);
            var shownSecondary=secondary==null?null:HudFont.fit(secondary,available);
            int textWidth=client.font.width(shown)+(showRange?rw+8:0);
            int width=Math.max(textWidth,shownSecondary==null?0:client.font.width(shownSecondary))+padding;
            int cardHeight=shownSecondary==null?18:29;
            pose.pushMatrix();pose.translate(x,y+7*marker);pose.scale(label,label);
            int left=-width/2,nameX=left+(boxed?8:0);
            int textY=boxed?7:(shownSecondary==null?4:3);
            int secondaryY=textY+(boxed?10:11);
            int rangeX=left+width-(boxed?8:0)-rw;
            if(boxed) {
                graphics.fill(left-1,2,left+width+1,2+cardHeight,withAlpha(0xff4b5678,alpha*.9f));
                graphics.fill(left,3,left+width,1+cardHeight,withAlpha(0xf20b1020,alpha));
                graphics.fill(left,3,left+width,5,tint);
            }
            if(boxed) {
                graphics.text(client.font,shown,nameX,textY,withAlpha(0xffeef0ff,alpha),true);
                if(showRange) graphics.text(client.font,range,rangeX,textY,tint,true);
                if(shownSecondary!=null)
                    graphics.text(client.font,shownSecondary,nameX,secondaryY,withAlpha(0xffc9cbd6,alpha),true);
            } else {
                readableText(graphics,client.font,shown,nameX,textY,withAlpha(0xfff4f3fa,alpha));
                if(showRange) readableText(graphics,client.font,range,rangeX,textY,tint);
                if(shownSecondary!=null)
                    readableText(graphics,client.font,shownSecondary,nameX,secondaryY,withAlpha(0xfff4f3fa,alpha));
            }
            pose.popMatrix();
    }
    private static void readableText(GuiGraphicsExtractor graphics,net.minecraft.client.gui.Font font,
        net.minecraft.network.chat.Component text,int x,int y,int color) {
        int outline=withAlpha(0xff05060a,(color>>>24)/255f);
        graphics.text(font,text,x-1,y,outline,false);
        graphics.text(font,text,x+1,y,outline,false);
        graphics.text(font,text,x,y-1,outline,false);
        graphics.text(font,text,x,y+1,outline,false);
        graphics.text(font,text,x,y,color,true);
    }
    private static int withAlpha(int color,float alpha) {
        return (Math.round(255*Math.max(0,Math.min(1,alpha)))<<24)|(color&0xffffff);
    }
    private static void circle(GuiGraphicsExtractor graphics,int radius,int color) {
        for(int y=-radius;y<=radius;y++) {
            int half=(int)Math.floor(Math.sqrt(radius*radius-y*y));
            graphics.fill(-half,y,half+1,y+1,color);
        }
    }
}

