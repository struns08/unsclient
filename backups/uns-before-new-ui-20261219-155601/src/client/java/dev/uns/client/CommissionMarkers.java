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
    private static final List<Landmark> LANDMARKS=List.of(
        new Landmark("Lava Springs",60,197,-15),
        new Landmark("Cliffside Veins",40,128,40),
        new Landmark("Rampart's Quarry",-100,150,-20),
        new Landmark("Upper Mines",-130,174,-50),
        new Landmark("Royal Mines",130,154,30),
        new Landmark("Glacite Walker",0,128,150)
    );
    private static final Set<String> DWARVEN_AREAS=Set.of(
        "Dwarven Mines","Lava Springs","Cliffside Veins","Rampart's Quarry","Upper Mines",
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
    private static List<Landmark> active=List.of();
    private static List<String> lastLines=List.of();
    private static String lastArea="";
    private static int lastX=Integer.MIN_VALUE,lastY,lastZ;
    private static void clear() {
        active=List.of();lastLines=List.of();lastArea="";lastX=Integer.MIN_VALUE;
    }
    static boolean inDwarven(Minecraft client) { return DWARVEN_AREAS.contains(SkyblockContext.area(client)); }
    public static void tick(Minecraft client) {
        if(!UnsClient.STATS.commissionMarkers || client.player==null) { clear(); return; }
        String area=SkyblockContext.area(client);
        List<Landmark> candidates=DWARVEN_AREAS.contains(area)?LANDMARKS:
            GLACITE_AREAS.contains(area)?GLACITE_LANDMARKS:List.of();
        if(candidates.isEmpty() || client.getConnection()==null) {clear();return;}
        List<String> lines=SkyblockContext.tabLines(client);
        int x=client.player.getBlockX(),y=client.player.getBlockY(),z=client.player.getBlockZ();
        // Watch each client tick, but only rebuild when a relevant input changes.
        if(x==lastX && y==lastY && z==lastZ && area.equals(lastArea) && lines.equals(lastLines)) return;
        lastX=x;lastY=y;lastZ=z;lastArea=area;lastLines=lines;
        if(lines.stream().noneMatch(s->s.toLowerCase(Locale.ROOT).startsWith("commissions"))) {active=List.of();return;}
        List<Landmark> found=new ArrayList<>();
        boolean inCommissions=false;
        for(String line:lines) {
            if(line.startsWith("Commissions")) {inCommissions=true;continue;}
            if(inCommissions && !line.startsWith(" ")) inCommissions=false;
            if(!inCommissions) continue;
            var match=LINE.matcher(line);
            if(!match.matches()) continue;
            String name=match.group(1);
            String lower=name.toLowerCase(Locale.ROOT);
            String landmarkName=null;
            for(var landmark:candidates)
                if(lower.contains(landmark.name.toLowerCase(Locale.ROOT))) {landmarkName=landmark.name;break;}
            if(landmarkName==null) continue;
            for(var landmark:candidates) if(landmark.name.equals(landmarkName)) {
                if(!found.contains(landmark)) found.add(landmark);
            }
        }
        active=List.copyOf(found);
    }
    static void render(GuiGraphicsExtractor graphics,DeltaTracker delta) {
        var client=Minecraft.getInstance();
        if(!UnsClient.STATS.commissionMarkers || active.isEmpty() || client.level==null
            || client.player==null || client.gui.screen()!=null || !SkyblockContext.onSkyblock(client)) return;
        for(var marker:active) drawWaypoint(graphics,marker.name,marker.x,marker.y,marker.z,0xffa997ff);
    }
    static void drawWaypoint(GuiGraphicsExtractor graphics,String name,double mx,double my,double mz,int color) {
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
            String range=Math.round(distance)+"m";
            int tw=client.font.width(name),rw=client.font.width(range),width=Math.max(tw,rw)+14;
            var pose=graphics.pose();pose.pushMatrix();pose.translate(x,y);pose.rotate((float)Math.PI/4);
            graphics.fill(-5,-5,5,5,0xff181c2e);
            graphics.fill(-4,-4,4,4,color);
            graphics.fill(-2,-2,2,2,0xfff0eaff);pose.popMatrix();
            graphics.fill(x-width/2,y+9,x+width/2,y+31,0xd9181c2e);
            graphics.fill(x-width/2,y+9,x+width/2,y+10,color);
            graphics.text(client.font,name,x-tw/2,y+11,0xffeef0ff,false);
            graphics.text(client.font,range,x-rw/2,y+21,color,false);
    }
}

