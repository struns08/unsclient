package dev.uns.client.dungeon;

import com.mojang.blaze3d.platform.InputConstants;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.material.MapColor;
import static dev.uns.client.dungeon.DungeonHistory.*;

final class DungeonLogScreen extends Screen {
    private static final int AQUA=0xff80ebda,WHITE=0xffeef2fb,MUTED=0xffa4b3cb;
    private static final DateTimeFormatter DATE=DateTimeFormatter.ofPattern("dd MMM yyyy   HH:mm",Locale.ROOT);
    private static final String[] PAGES={"Layouts","Secrets","Rooms","Puzzles","Wither doors","Puzzle counts","Floors"};
    private final List<Snapshot> runs;
    private final List<Snapshot> full;
    private final Screen back;
    private final String filter;
    private final Map<Integer,Integer> distribution=new TreeMap<>(),locks=new TreeMap<>(),puzzleCounts=new TreeMap<>();
    private final List<String> floors;
    private final List<String> rooms,puzzles;
    private final String averages;
    private int index,page,offset;

    DungeonLogScreen(Screen back,List<Snapshot> runs,int index,int page,String filter) {
        super(Component.literal("Dungeon history"));
        this.runs=runs;this.index=index;this.back=back;this.page=page;this.filter=filter;
        full=runs.stream().filter(Snapshot::complete).toList();
        var grouped=new TreeMap<String,Integer>();
        for(var run:full) {
            distribution.merge(run.secrets(),1,Integer::sum);
            locks.merge(run.doors(),1,Integer::sum);
            puzzleCounts.merge(run.puzzles().size(),1,Integer::sum);
            grouped.merge(run.floor(),1,Integer::sum);
        }
        floors=grouped.entrySet().stream().map(e->e.getKey()+"   ·   "+e.getValue()+" runs   ·   "+
            decimal(100d*e.getValue()/full.size())+"%").toList();
        rooms=frequency(false);puzzles=frequency(true);
        averages=full.isEmpty()?"No complete layouts yet":full.size()+" complete   ·   "+
            decimal(full.stream().mapToInt(Snapshot::secrets).average().orElse(0))+" secrets   ·   "+
            decimal(full.stream().mapToInt(Snapshot::doors).average().orElse(0))+" locks   ·   "+
            decimal(full.stream().mapToInt(r->r.puzzles().size()).average().orElse(0))+" puzzles   ·   "+
            decimal(full.stream().mapToDouble(Snapshot::rating).average().orElse(0))+" rating";
    }
    private List<String> frequency(boolean puzzle) {
        Map<String,Integer> counts=new TreeMap<>();
        for(var run:full) run.tiles().stream().filter(t->t.index()==t.leader() && (t.color()==66)==puzzle)
            .map(Tile::name).distinct().forEach(name->counts.merge(name,1,Integer::sum));
        return counts.entrySet().stream().sorted(Map.Entry.<String,Integer>comparingByValue().reversed())
            .map(e->decimal(100d*e.getValue()/full.size())+"%    "+e.getKey()+"   ("+e.getValue()+")").toList();
    }
    @Override public void onClose() {minecraft.gui.setScreen(back);}
    @Override public boolean keyPressed(KeyEvent key) {
        int step=switch(key.key()) {
            case InputConstants.KEY_LEFT -> -1;
            case InputConstants.KEY_RIGHT -> 1;
            case InputConstants.KEY_TAB -> 0;
            default -> 2;
        };
        if(step==2) return super.keyPressed(key);
        navigate(step);
        return true;
    }
    private void navigate(int step) {
        if(step==0) {page=(page+1)%PAGES.length;offset=0;}
        else if(page==0 && !runs.isEmpty()) index=Math.floorMod(index+step,runs.size());
        else if(page==2 || page==3 || page==6) offset=Math.floorMod(offset+step,Math.max(1,(table().size()+9)/10));
    }
    @Override public boolean mouseClicked(MouseButtonEvent event,boolean doubleClick) {
        if(event.button()==InputConstants.MOUSE_BUTTON_LEFT && event.y()>=height-25 && event.y()<height-7) {
            int dx=(int)event.x()-width/2;
            if(dx>=-140 && dx<140) {
                if(dx>=70) onClose();
                else navigate(dx<-70?-1:dx<0?1:0);
                return true;
            }
        }
        return super.mouseClicked(event,doubleClick);
    }
    private List<String> table() {return page==2?rooms:page==3?puzzles:floors;}
    private void center(GuiGraphicsExtractor g,String text,int y,int color) {
        g.centeredText(font,Component.literal(font.plainSubstrByWidth(text,width-12)),width/2,y,color);
    }
    @Override public void extractRenderState(GuiGraphicsExtractor g,int mx,int my,float dt) {
        super.extractRenderState(g,mx,my,dt);
        int w=Math.min(410,width-14),x=(width-w)/2;
        g.fill(x,5,x+w,height-5,0xf0121724);
        g.fill(x,5,x+w,7,AQUA);
        center(g,(filter.isEmpty()?"All floors":filter)+"   /   "+PAGES[page]+"   ·   "+runs.size()+" runs",14,AQUA);
        for(int i=0;i<4;i++) {
            int left=width/2-140+i*70;
            boolean hover=mx>=left && mx<left+70 && my>=height-25 && my<height-7;
            g.fill(left+1,height-25,left+69,height-7,hover?0xff345067:0xff1c2a3c);
            String label=switch(i) {case 0->"← Previous";case 1->"Next →";case 2->"Next view";default->"Back";};
            g.centeredText(font,Component.literal(label),left+35,height-20,hover?AQUA:WHITE);
        }
        if(runs.isEmpty()) {
            center(g,"No saved dungeons",height/2-11,WHITE);
            center(g,"Enable Dungeon history in Dungeons to log runs.",height/2+5,MUTED);
            return;
        }
        if(page==0) {layout(g,mx,my);return;}
        DungeonMap.label(g,averages,width/2,32,w-16,WHITE,1f);
        if(full.isEmpty()) return;
        if(page==1 || page==4 || page==5) graph(g,mx,my,x+22,w-44,page==1?distribution:page==4?locks:puzzleCounts);
        else {
            var list=table();
            int dy=Math.min(16,(height-90)/10);
            for(int i=0;i<10 && offset*10+i<list.size();i++) {
                int y=50+i*dy;
                if(i%2==0) g.fill(x+14,y-2,x+w-14,y+dy-2,0x212e536c);
                g.text(font,list.get(offset*10+i),x+23,y,i==0?AQUA:WHITE,false);
            }
            center(g,"Share of runs   ·   Page "+(offset+1)+" / "+Math.max(1,(list.size()+9)/10),height-34,MUTED);
        }
    }
    private void graph(GuiGraphicsExtractor g,int mx,int my,int left,int w,Map<Integer,Integer> distribution) {
        int peak=Collections.max(distribution.values()),bottom=height-55;
        int i=0,n=distribution.size();
        String hint="Hover a bar for the count and share of runs";
        for(var e:distribution.entrySet()) {
            int x=left+i*w/n,right=left+(i+1)*w/n,y=bottom-e.getValue()*(bottom-55)/peak;
            boolean hover=mx>=x && mx<right && my>=50 && my<=bottom+11;
            g.fill(x,y,Math.max(x+1,right-2),bottom,hover?0xffffca73:0xff4abcad);
            if(hover) hint=e.getKey()+" "+PAGES[page].toLowerCase(Locale.ROOT)+" · "+e.getValue()+" runs · "+decimal(100d*e.getValue()/full.size())+"%";
            if(i%Math.max(1,(n*22+w-1)/w)==0) g.text(font,""+e.getKey(),x,bottom+4,MUTED,false);
            i++;
        }
        center(g,hint,height-34,WHITE);
    }
    private void layout(GuiGraphicsExtractor g,int mx,int my) {
        var run=runs.get(index);
        center(g,"#"+(index+1)+"   ·   "+DATE.format(Instant.ofEpochMilli(run.time()).atZone(ZoneId.systemDefault()))+
            "   ·   Rating "+decimal(run.rating()),29,WHITE);
        center(g,run.summary(),42,MUTED);
        int size=Math.max(8,(Math.min(width-38,height-96))/6);
        int left=width/2-3*size,top=56;
        var grid=new Tile[36];
        for(var tile:run.tiles()) grid[tile.index()]=tile;
        String hint="Hover a room for details";
        for(var tile:run.tiles()) {
            int i=tile.index(),x=left+i%6*size,y=top+i/6*size;
            int color=MapColor.getColorFromPackedId(tile.color());
            g.fill(x,y,x+size-3,y+size-3,color);
            boolean east=i%6!=5 && grid[i+1]!=null && grid[i+1].leader()==tile.leader();
            boolean south=i<30 && grid[i+6]!=null && grid[i+6].leader()==tile.leader();
            if(east) g.fill(x+size-3,y,x+size,y+size-3,color);
            else if(tile.east()!=0) g.fill(x+size-3,y+size/2-3,x+size,y+size/2+1,door(tile.east()));
            if(south) g.fill(x,y+size-3,x+size-3,y+size,color);
            else if(tile.south()!=0) g.fill(x+size/2-3,y+size-3,x+size/2+1,y+size,door(tile.south()));
            if(tile.secrets()>0) g.centeredText(font,Component.literal(""+tile.secrets()),x+(size-3)/2,y+size/2-5,WHITE);
            if(mx>=x && mx<x+size && my>=y && my<y+size && grid[tile.leader()]!=null) {
                var room=grid[tile.leader()];
                hint=room.name()+"   ·   "+room.secrets()+" secrets   ·   "+room.crypts()+" crypts   ·   "+decimal(room.rating());
                g.fill(x,y,x+size-3,y+size-3,0x44ffffff);
            }
        }
        center(g,hint,height-34,AQUA);
    }
    private static int door(int code) {return code==119?0xffaf8fff:code==18?0xffff5060:0xffafa390;}

    // IllegalMap layout strings interleave horizontal and vertical door rows on an 11x11 grid.
    private record Legacy(int id,String name,int color,int secrets,int crypts,double rating) {}
    static Snapshot decode(String value) {
        if(!value.matches("(E|[FM][1-7]);[0-9]{1,13};[0-9]{108};[01239]{60}")) return null;
        var fields=value.split(";");
        Map<Integer,Legacy> definitions=new HashMap<>();
        for(var d:RoomIndex.json("legacy-rooms.json",Legacy[].class)) definitions.put(d.id,d);
        Map<Integer,Integer> leaders=new HashMap<>();
        var tiles=new ArrayList<Tile>();
        int[] door={63,119,18,30,0,0,0,0,0,0};
        for(int i=0;i<36;i++) {
            int id=Integer.parseInt(fields[2].substring(3*i,3*i+3));
            if(id==999) continue;
            var def=definitions.getOrDefault(id,new Legacy(id,"Unknown",63,0,0,0));
            if(id!=998) leaders.putIfAbsent(id,i);
            int leader=leaders.getOrDefault(id,i),p=i/6*11+i%6;
            int east=i%6==5?0:door[fields[3].charAt(p)-'0'],south=i>=30?0:door[fields[3].charAt(p+5)-'0'];
            tiles.add(new Tile(i,leader,def.name,def.color,i==leader?def.secrets:0,i==leader?def.crypts:0,
                i==leader?def.rating:0,east,south));
        }
        return new Snapshot(Long.parseLong(fields[1]),fields[0],true,tiles);
    }
}
