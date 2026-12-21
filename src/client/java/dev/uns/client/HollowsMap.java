package dev.uns.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import java.util.*;
import java.util.regex.Pattern;

/** Regional Crystal Hollows map with lobby-local discovered locations. */
final class HollowsMap {
    private static final Identifier MAP=Identifier.fromNamespaceAndPath("uns","textures/gui/crystal_regions.png");
    enum Place {
        UNKNOWN("Unknown",0xffeeeeee,null,true),
        JUNGLE_TEMPLE("Jungle Temple",0xffa960d1,"[NPC] Kalhuiki Door Guardian:",false),
        MINES_OF_DIVAN("Mines of Divan",0xff48c66b,"Jade Crystal",false),
        GOBLIN_QUEENS_DEN("Goblin Queen's Den",0xffef8b39,"Amber Crystal",false),
        LOST_PRECURSOR_CITY("Lost Precursor City",0xff45c9cd,"Sapphire Crystal",false),
        KHAZAD_DUM("Khazad-dûm",0xffffd447,"Topaz Crystal",false),
        FAIRY_GROTTO("Fairy Grotto",0xffff82b7,null,true),
        DRAGONS_LAIR("Dragon's Lair",0xffffb83e,"[NPC] Golden Dragon:",false),
        CORLEONE("Corleone",0xffeeeeee,null,true),
        KING_YOLKAR("King Yolkar",0xffec514b,"[NPC] King Yolkar:",true),
        ODAWA("Odawa",0xffdf58d1,"[NPC] Odawa:",true),
        KEY_GUARDIAN("Key Guardian",0xffbfc4ca,null,true),
        XALX("Xalx",0xff47bb60,"[NPC] Xalx:",true);
        final String label,trigger;
        final int color;
        final boolean small;
        Place(String label,int color,String trigger,boolean small) {
            this.label=label;this.color=color;this.trigger=trigger;this.small=small;
        }
        static Place named(String name) {
            for(Place p:values()) if(p.label.equalsIgnoreCase(name) || p.name().equalsIgnoreCase(name)) return p;
            return null;
        }
    }
    private static final Pattern COORDS=Pattern.compile("(?<!\\d)(\\d{3})[, ]+\\s*(\\d{2,3})[, ]+\\s*(\\d{3})(?!\\d)");
    private final Map<Place,BlockPos> spots=new EnumMap<>(Place.class);
    private final Map<Place,BlockPos> local=new EnumMap<>(Place.class);
    private Object world;
    static boolean valid(BlockPos p) {
        return p.getX()>=202 && p.getX()<=823 && p.getZ()>=202 && p.getZ()<=823 && p.getY()>=31 && p.getY()<=188;
    }
    void reset() { world=null;spots.clear();local.clear(); }
    void tick(Minecraft client) {
        if(client.level==null || client.player==null) {reset();return;}
        if(world!=client.level) {reset();world=client.level;}
        Place place=Place.named(SkyblockContext.area(client));
        if(place!=null && place!=Place.UNKNOWN) discover(place,client.player.blockPosition());
    }
    private void discover(Place place,BlockPos pos) {
        if(!valid(pos) || spots.containsKey(place)) return;
        add(place,pos);
        local.put(place,pos.immutable());
        CrystalSharing.publish(place,pos);
    }
    void add(Place place,BlockPos pos) {
        if(place==null || !valid(pos)) return;
        BlockPos unknown=spots.get(Place.UNKNOWN);
        if(unknown!=null && unknown.distSqr(pos)<2500) spots.remove(Place.UNKNOWN);
        spots.put(place,pos.immutable());
    }
    void addShared(Place place,BlockPos pos) {
        if(!spots.containsKey(place)) add(place,pos);
    }
    Map<Place,BlockPos> snapshot() { return Map.copyOf(spots); }
    void drawWaypoints(GuiGraphicsExtractor g) {
        for(var entry:spots.entrySet()) {
            Place place=entry.getKey();BlockPos pos=entry.getValue();
            CommissionMarkers.drawWaypoint(g,place.label,pos.getX(),pos.getY(),pos.getZ(),place.color);
        }
    }
    Map<Place,BlockPos> localSnapshot() { return Map.copyOf(local); }
    void chat(Minecraft client,String raw) {
        if(client.player==null) return;
        String line=raw.replaceAll("§.","").strip();
        for(Place place:Place.values()) if(place.trigger!=null && line.contains(place.trigger)) {
            discover(place,client.player.blockPosition());return;
        }
        int colon=line.indexOf(':');
        if(colon<0) return;
        String message=line.substring(colon+1).toLowerCase(Locale.ROOT);
        var m=COORDS.matcher(message);
        if(!m.find()) return;
        BlockPos pos=new BlockPos(Integer.parseInt(m.group(1)),Integer.parseInt(m.group(2)),Integer.parseInt(m.group(3)));
        if(!valid(pos)) return;
        for(Place place:Place.values()) if(message.contains(place.label.toLowerCase(Locale.ROOT))) {
            if(!spots.containsKey(place)) add(place,pos);
            return;
        }
        if(!spots.containsKey(Place.UNKNOWN)) add(Place.UNKNOWN,pos);
    }
    void draw(GuiGraphicsExtractor g,HudLayout.Bounds bounds) {
        var pose=g.pose();
        pose.pushMatrix();
        pose.translate(bounds.x(),bounds.y());
        pose.scale(bounds.width()/174f,bounds.height()/194f);
        g.blit(MAP,12,34,162,184,0,1,0,1);
        for(var e:spots.entrySet()) {
            BlockPos p=e.getValue();Place place=e.getKey();
            int x=12+Math.round((p.getX()-202)*150f/621),y=34+Math.round((p.getZ()-202)*150f/621);
            int radius=place.small?2:4;
            g.fill(Math.max(12,x-radius),Math.max(34,y-radius),Math.min(162,x+radius),Math.min(184,y+radius),place.color);
        }
        var client=Minecraft.getInstance();
        if(client.player!=null && client.level==world && valid(client.player.blockPosition())) {
            float x=12+(float)((client.player.getX()-202)*150/621);
            float y=34+(float)((client.player.getZ()-202)*150/621);
            pose.pushMatrix();pose.translate(x,y);
            pose.rotate((float)Math.toRadians(client.player.getYRot()+180));
            for(int row=0;row<7;row++) {
                int half=Math.min(3,row/2);
                g.fill(-half-1,-4+row,half+2,-3+row,0xff171e25);
                if(row>0 && row<6) g.fill(-half,-4+row,half+1,-3+row,0xfffff2d6);
            }
            pose.popMatrix();
        }
        pose.popMatrix();
    }
}
