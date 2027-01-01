package dev.uns.client.dungeon;

import java.util.*;
import java.util.regex.Pattern;

/** GUI-space geometry is shared by painting and mouse hit testing. */
final class LeapMenuRules {
    record MapBox(float x,float y,float size) {
        boolean contains(double mx,double my) {return mx>=x && my>=y && mx<x+size && my<y+size;}
        double localX(double x) {return (x-this.x)*128/size;}
        double localY(double y) {return (y-this.y)*128/size;}
    }
    record Target(String name,int x,int y,boolean eligible) {}
    record Member(String name,int index,boolean dead) {}
    /** Hypixel's non-FRAME decorations follow alive tab-list players after self. */
    static List<String> orderedNames(List<Member> members,String own,int decorations) {
        if(members.stream().noneMatch(m->m.name.equals(own)&&m.index==0&&!m.dead))return List.of();
        var alive=members.stream().filter(m->!m.dead&&!m.name.equals(own)).sorted(Comparator.comparingInt(Member::index)).toList();
        if(alive.size()!=decorations||alive.stream().anyMatch(m->m.index<1||m.index>4)
            ||alive.stream().map(Member::index).distinct().count()!=alive.size()
            ||alive.stream().map(Member::name).distinct().count()!=alive.size())return List.of();
        return alive.stream().map(Member::name).toList();
    }
    record Box(float x,float y,float width,float height) {
        boolean contains(double mx,double my) {return mx>=x&&my>=y&&mx<x+width&&my<y+height;}
    }
    record Large(MapBox map,Box health,Box close) {
        Box card(int index,int count) {
            float scale=health.width/(94*count+8);
            return new Box(health.x+(4+94*index)*scale,health.y+2*scale,94*scale,30*scale);
        }
    }
    static Large large(int width,int height,int count) {
        int players=Math.clamp(count,1,4);float w=Math.min(width-16,94*players+8),scale=w/(94*players+8);
        var health=new Box((width-w)/2,32,w,34*scale);
        float top=health.y+health.height+10,size=Math.max(32,Math.min(width-24,height-top-26));
        return new Large(new MapBox((width-size)/2,top,size),health,new Box(width-28,8,20,18));
    }
    static String onlyInRoom(List<Target> targets,int room,java.util.function.ToIntFunction<Target> roomOf) {
        if(room<0)return null;
        String chosen=null;
        for(var t:targets)if(t.eligible&&roomOf.applyAsInt(t)==room) {
            if(chosen!=null&&!chosen.equals(t.name))return null;
            chosen=t.name;
        }
        return chosen;
    }
    static MapBox map(int width,int height,int left,int top,int inventoryWidth) {
        int available=width-(left+inventoryWidth+8);
        if(available<48 || height-top<48) return null;
        float size=Math.min(128,Math.min(available,height-top-4));
        return new MapBox(left+inventoryWidth+4,top,size);
    }
    static String target(List<Target> targets,double x,double y,double radius) {
        String chosen=null;double best=radius*radius;boolean tied=false;
        for(var t:targets) if(t.eligible) {
            double d=(x-t.x)*(x-t.x)+(y-t.y)*(y-t.y);
            if(d<=best) {
                if(chosen!=null && Math.abs(best-d)<.001) {tied=true;continue;}
                best=d;chosen=t.name;tied=false;
            }
        }
        return tied?null:chosen;
    }
    private static final Pattern HEALTH=Pattern.compile("^\\[[A-Z]]\\s+(\\w{1,16})\\s+([\\d,]+)(?:\\s*[❤♥])?$");
    static Map<String,String> health(List<String> board) {
        var result=new HashMap<String,String>();
        for(String line:board) {var m=HEALTH.matcher(line.replaceAll("§.","").strip());if(m.matches())result.put(m.group(1),m.group(2));}
        return result;
    }
    private LeapMenuRules() {}
}
