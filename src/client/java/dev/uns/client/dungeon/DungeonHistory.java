package dev.uns.client.dungeon;

import com.google.gson.Gson;
import java.io.IOException;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.*;
import static dev.uns.client.DungeonTools.*;
import static dev.uns.client.dungeon.DungeonManager.*;
import static dev.uns.client.dungeon.DungeonRun.*;

/** The log stores layouts, not player identities. Visit and clear estimates live for one run. */
public final class DungeonHistory {
    private static final Gson JSON=new Gson();
    private static final Path FILE=FabricLoader.getInstance().getConfigDir().resolve("uns-dungeons.jsonl");
    private static final Map<String,Member> members=new LinkedHashMap<>();
    private static int stable;
    private static boolean reported,saved,performance;
    private static long entered;
    private static Snapshot latest;
    private static CompletableFuture<Void> writing=CompletableFuture.completedFuture(null);
    private static final class Member {
        final int[] visits=new int[36];
        int position=-1,lastTick=-1,deaths,clears,solo;
    }
    record Tile(int index,int leader,String name,int color,int secrets,int crypts,double rating,int east,int south) {}
    record Snapshot(long time,String floor,boolean complete,List<Tile> tiles) {
        int secrets() {return tiles.stream().mapToInt(Tile::secrets).sum();}
        int crypts() {return tiles.stream().mapToInt(Tile::crypts).sum();}
        double rating() {return tiles.stream().mapToDouble(Tile::rating).sum();}
        int doors() {return tiles.stream().mapToInt(t->(t.east==119?1:0)+(t.south==119?1:0)).sum();}
        List<String> puzzles() {return tiles.stream().filter(t->t.leader==t.index && t.color==66).map(Tile::name).toList();}
        String summary() {
            return floor+(complete?"":" · partial")+" · "+secrets()+" secrets · "+crypts()+" crypts · "+doors()+" Wither doors";
        }
    }
    static void reset() {members.clear();stable=0;reported=saved=performance=false;}
    static void enter() {reset();entered=now();DungeonCatalog.refresh();}
    private static DungeonLayout.Cell at(BlockPos pos) {
        var map=DungeonMap.layout;
        if(map==null || pos==null) return null;
        var tile=RoomIndex.tile(pos);
        return map.cell((tile.getX()-DungeonLayout.FIRST)/32,(tile.getZ()-DungeonLayout.FIRST)/32);
    }
    static DungeonLayout.Cell current() {
        var player=Minecraft.getInstance().player;
        return player==null?null:at(player.blockPosition());
    }
    static void position(String name,BlockPos pos) {
        var tile=at(pos);
        if(tile==null || started==0 || !group(PARTY_STATS)) return;
        var m=members.computeIfAbsent(name,n->new Member());
        if(m.lastTick!=ticks) m.visits[tile.index()]++;
        m.position=tile.index();m.lastTick=ticks;
    }
    static void death(String name) {
        if(!group(PARTY_STATS)) return;
        if(name.equalsIgnoreCase("You") && Minecraft.getInstance().player!=null)
            name=Minecraft.getInstance().player.getGameProfile().name();
        members.computeIfAbsent(name,n->new Member()).deaths++;
    }
    public record Detail(String name,String description) {}
    public static String location() {
        var c=current();
        return c==null || !c.known() || isInBoss()?"No active room":c.title()+" · "+c.found()+"/"+c.total()+" secrets";
    }
    public static String mimicStatus() {
        if(!on("scanMimic")) return "Enable Mimic Finder to scan for extra trapped chests.";
        if(!active() || !floor.endsWith("6") && !floor7()) return "Available on F6, F7, M6 and M7.";
        if(stats.mimic) return "Mimic defeated.";
        if(DungeonMap.layout!=null) for(var c:DungeonMap.layout.cells)
            if(c.mimic) return "Suspected room · "+c.title();
        return "No extra trapped chest detected yet.";
    }
    public static String rescan() {
        if(!active() || isInBoss() || finished) return "Enter a dungeon before rescanning.";
        if(!DungeonMap.enabled()) return "Enable Dungeon Map to rescan.";
        DungeonDoors.reset();
        DungeonMap.layout=new DungeonLayout();
        stable=0;
        return "Rescanning loaded rooms.";
    }
    public static List<Detail> doors() {
        var here=current();
        if(here==null || isInBoss()) return List.of();
        return DungeonDoors.route(DungeonMap.layout,here,10).stream()
            .map(edge->new Detail(edge.color()==18?"Blood door":"Wither door",edge.pos().toShortString())).toList();
    }
    public static List<Detail> players() {
        return members.entrySet().stream().map(entry->{
            var m=entry.getValue();
            var finds=DungeonSecrets.contributions.get(entry.getKey());
            String summary=m.clears+" clears ("+m.solo+" solo) · "+(finds==null?"?":finds)+" secrets · "+m.deaths+" deaths · "+
                decimal(Arrays.stream(m.visits).sum()/20d)+"s";
            return new Detail(entry.getKey(),summary);
        }).toList();
    }
    /** Aggregate by current room leader so pre-identification visits survive room merges. */
    public static List<Detail> visits(String player) {
        var map=DungeonMap.layout;
        if(map==null) return List.of();
        List<Detail> result=new ArrayList<>();
        for(var room:map.cells) if(room.known() && room==room.leader) {
            var times=new StringJoiner(" · ");
            members.forEach((name,m)->{
                if(!player.isEmpty() && !player.equals(name)) return;
                int time=0;
                for(var c:map.cells) if(c.leader==room) time+=m.visits[c.index()];
                if(time>0) times.add((player.isEmpty()?name+" ":"")+decimal(time/20d)+"s");
            });
            if(times.length()!=0 || player.isEmpty()) result.add(new Detail(room.title(),times.length()==0?"No observed visits":times.toString()));
        }
        return result;
    }
    static String decimal(double value) {return String.format(Locale.ROOT,"%.1f",value);}
    static void performance() {
        if(members.isEmpty()) {local("No observed player activity.");return;}
        var player=Minecraft.getInstance().player;
        if(player==null) return;
        local("Observed clears (solo) · secrets · deaths · room time");
        members.forEach((name,m)->{
            var visits=new LinkedHashMap<DungeonLayout.Cell,Integer>();
            if(DungeonMap.layout!=null) for(var tile:DungeonMap.layout.cells) {
                int time=m.visits[tile.index()];
                if(time>0) visits.merge(tile.leader,time,Integer::sum);
            }
            var hover=Component.literal(name+" · "+visits.size()+" rooms").withColor(0x80ebda);
            visits.entrySet().stream().sorted(Map.Entry.<DungeonLayout.Cell,Integer>comparingByValue().reversed())
                .forEach(e->hover.append(Component.literal("\n"+e.getKey().title()+" · "+decimal(e.getValue()/20d)+"s").withColor(0xe0efff)));
            String finds=DungeonSecrets.contributions.containsKey(name)?DungeonSecrets.contributions.get(name).toString():"?";
            String text=name+" · "+m.clears+" ("+m.solo+") · "+finds+" · "+m.deaths+" · "+decimal(Arrays.stream(m.visits).sum()/20d)+"s";
            player.sendSystemMessage(Component.literal(text).withColor(0xe0efff)
                .withStyle(style->style.withHoverEvent(new HoverEvent.ShowText(hover))));
        });
    }
    static Snapshot snapshot(DungeonLayout map,boolean full) {
        var tiles=new ArrayList<Tile>();
        for(var c:map.cells) if(c.known() && DungeonMap.inside(c)) {
            boolean root=c.leader==c;
            tiles.add(new Tile(c.index(),c.leader.index(),c.title(),c.color(),root?c.total():0,root?c.crypts():0,
                root?c.rating():0,c.eastLocked?119:c.eastDoor,c.southLocked?119:c.southDoor));
        }
        return new Snapshot(entered,floor,full,List.copyOf(tiles));
    }
    static void tick(DungeonLayout map) {
        if(group(PARTY_STATS) && started!=0) for(var c:map.cells) {
            if(c.leader!=c || c.firstClear!=0 || c.checkmark!=30 && c.checkmark!=34 || c.color()==30 || c.color()==82) continue;
            c.firstClear=ticks;
            var present=members.values().stream().filter(m->m.position>=0 && ticks-m.lastTick<=5 && map.cells[m.position].leader==c).toList();
            for(var m:present) {m.clears++;if(present.size()==1) m.solo++;}
        }
        if(finished && !performance && on("showPlayerPerformances")) {performance=true;performance();}
        if((reported && (saved || !on("logDungeons"))) || floor.isBlank() || !map.hasRooms()) return;
        boolean full=map.complete();
        if(full) stable++;else stable=0;
        if(stable<20 && !finished && !isInBoss()) return;
        if(!reported) {
            reported=true;
            latest=snapshot(map,full);
            if(on("scanInfo")) {
                local(latest.summary());
                if(!latest.puzzles().isEmpty()) local("Puzzles · "+String.join(", ",latest.puzzles()));
            }
            if(on("logDungeonChatInfo")) local("Layout rating "+decimal(latest.rating())+(full?"":" (partial)"));
        }
        if(!saved && on("logDungeons")) {
            saved=true;
            var run=latest;
            writing=writing.thenRunAsync(()->{
                try {
                    Files.createDirectories(FILE.getParent());
                    Files.writeString(FILE,JSON.toJson(run)+"\n",StandardOpenOption.CREATE,StandardOpenOption.APPEND);
                } catch(IOException e) {Minecraft.getInstance().execute(()->local("Could not save dungeon history."));}
            });
        }
    }
    private static List<Snapshot> read(String filter) {
        var logs=new ArrayList<Snapshot>();
        if(!Files.exists(FILE)) return logs;
        try(var lines=Files.newBufferedReader(FILE)) {
            String line;
            while((line=lines.readLine())!=null) try {
                var run=JSON.fromJson(line,Snapshot.class);
                if(run==null || run.floor==null || run.tiles==null || run.tiles.size()>36 || !filter.isEmpty() && !run.floor.equals(filter)) continue;
                if(run.tiles.stream().allMatch(t->t!=null && t.name!=null && t.index>=0 && t.index<36 && t.leader>=0 && t.leader<36
                    && t.color>=0 && t.color<=119 && t.secrets>=0 && t.secrets<=99)) logs.add(run);
            } catch(RuntimeException ignored) {} // Keep older runs usable after a truncated write.
        } catch(IOException e) {throw new java.io.UncheckedIOException(e);}
        Collections.reverse(logs);return logs;
    }
    public enum View { LAYOUTS, SECRETS, ROOMS, PUZZLES, DOORS, PUZZLE_COUNTS, FLOORS }
    public static String preview(Screen parent,boolean fromClipboard) {
        var mc=Minecraft.getInstance();
        var run=fromClipboard?DungeonLogScreen.decode(mc.keyboardHandler.getClipboard().strip()):
            active() && DungeonMap.available()?snapshot(DungeonMap.layout,DungeonMap.layout.complete()):latest;
        if(run==null) return fromClipboard?"No valid IllegalMap layout on the clipboard.":"No current or recent layout.";
        mc.gui.setScreen(new DungeonLogScreen(parent,List.of(run),0,0,run.floor));
        return "";
    }
    public static void open(Screen parent,View view,String filter) {
        var mc=Minecraft.getInstance();
        writing.thenApplyAsync(v->read(filter)).whenComplete((runs,error)->mc.execute(()->{
            if(mc.gui.screen()!=parent) return;
            if(error!=null) {local("Could not read dungeon history.");return;}
            mc.gui.setScreen(new DungeonLogScreen(parent,runs,0,view.ordinal(),filter));
        }));
    }
}
