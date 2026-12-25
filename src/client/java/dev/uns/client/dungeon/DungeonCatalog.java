package dev.uns.client.dungeon;

import com.google.gson.Gson;
import com.google.gson.JsonParser;
import dev.uns.client.UnsClient;
import java.net.URI;
import java.net.http.*;
import java.time.Duration;
import java.util.*;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import static dev.uns.client.DungeonTools.*;
import static dev.uns.client.dungeon.DungeonLayout.*;

/** Local overrides and optional, data-only refresh. Never replace the packaged room index. */
public final class DungeonCatalog {
    private static final Gson JSON=new Gson();
    private static final Set<String> TYPES=Set.of("NORMAL","RARE","ENTRANCE","BLOOD","FAIRY","TRAP","CHAMPION","PUZZLE");
    private static final Map<Integer,Definition> custom=new HashMap<>(),remote=new HashMap<>();
    private static final Map<String,Double> ratings=new HashMap<>();
    private static boolean loaded,requested,checked;
    private static final String KEY="dungeons.customRooms";
    private static final String REFERENCE="https://raw.githubusercontent.com/UnclaimedBloom6/IllegalMap/main/";

    static Definition local(int core) {
        if(!loaded) {
            loaded=true;
            try {
                for(var def:JSON.fromJson(UnsClient.STATS.textOption(KEY,"[]"),Definition[].class))
                    if(valid(def)) for(int id:def.cores()) custom.put(id,def);
            } catch(RuntimeException ignored) {DungeonRun.local("Could not read personal room definitions.");}
        }
        return group(ROOM_EDITOR)?custom.getOrDefault(core,remote.get(core)):remote.get(core);
    }
    static double rating(Definition room) {return ratings.getOrDefault(key(room.name()),room.rating());}
    private static String key(String name) {return name.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]","");}
    private static boolean valid(Definition d) {
        return d!=null && d.name()!=null && !d.name().isBlank() && d.name().length()<=50 && !d.name().contains("§")
            && d.type()!=null && TYPES.contains(d.type()) && d.shape()!=null && d.cores()!=null && d.cores().length<=64
            && d.crypts()>=0 && d.crypts()<=100 && d.maxSecrets()>=0 && d.maxSecrets()<=99 && d.trappedChests()>=0;
    }
    static void refresh() {
        local(0);
        if(!requested && on("autoFetchRooms")) {
            requested=true;
            fetch("https://raw.githubusercontent.com/odtheking/Odin/main/src/main/resources/assets/odin/rooms.json",body->{
                Map<Integer,Definition> found=new HashMap<>();
                for(var d:JSON.fromJson(body,Definition[].class)) if(valid(d)) for(int core:d.cores()) {
                    if(!CORES.containsKey(core)) found.put(core,found.containsKey(core)?null:d);
                }
                found.values().removeIf(Objects::isNull);
                remote.putAll(found);
                reidentify();
                if(!found.isEmpty()) DungeonRun.local("Loaded "+found.size()+" additional room signatures.");
            });
            fetch(REFERENCE+"utils/rooms.json",body->{
                for(var entry:JsonParser.parseString(body).getAsJsonArray()) {
                    var r=entry.getAsJsonObject();
                    if(!r.has("name")) continue;
                    double n;
                    if(r.has("roomScore")) n=r.get("roomScore").getAsDouble();
                    else if(r.has("clearScore") && r.has("secretScore")) n=(r.get("clearScore").getAsDouble()+r.get("secretScore").getAsDouble())/2;
                    else continue;
                    if(n>=0 && n<=100) ratings.put(key(r.get("name").getAsString()),n);
                }
            });
        }
        if(!checked && on("notifyMapUpdates")) {
            checked=true;
            fetch(REFERENCE+"metadata.json",body->{
                String version=JsonParser.parseString(body).getAsJsonObject().get("version").getAsString();
                if(version.matches("[0-9]{1,4}(\\.[0-9]{1,4}){1,3}") &&
                    Runtime.Version.parse(version.replaceAll("(\\.0)+$","")).compareTo(Runtime.Version.parse("5.7.2"))>0)
                    DungeonRun.local("A newer IllegalMap reference is available · "+version);
            });
        }
    }
    private static class Network {
        static final HttpClient CLIENT=HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
    }
    private static void fetch(String url,Consumer<String> reader) {
        var request=HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(10)).build();
        Network.CLIENT.sendAsync(request,HttpResponse.BodyHandlers.ofString()).whenComplete((r,err)->
            Minecraft.getInstance().execute(()->{
                try {
                    if(err==null && r.statusCode()==200 && r.body().length()<1_000_000) {reader.accept(r.body());return;}
                } catch(RuntimeException ignored) {}
                DungeonRun.local("Could not refresh "+url.substring(url.lastIndexOf('/')+1)+". Bundled data is still available.");
            }));
    }
    public static void reidentify() {
        var map=DungeonMap.layout;
        if(map==null) return;
        for(var c:map.cells) if(c.scanned) c.identify(c.core);
        map.refresh();
    }
    public static List<String> personalRooms() {
        local(0);
        return custom.values().stream().map(Definition::name).distinct().sorted().toList();
    }
    public static String remove(String name) {
        local(0);
        if(!custom.values().removeIf(d->d.name().equals(name))) return "No personal entry selected.";
        persist();
        return "Removed personal data for "+name+".";
    }
    public static String saveRoom(String name,String type,int secrets,boolean miniboss,boolean addSignature) {
        if(!group(ROOM_EDITOR)) return "Enable Room Editor to record a room.";
        name=name.strip();
        String k=key(name);
        if(k.isEmpty() || name.length()>50) return "Enter a room name up to 50 characters.";
        var here=DungeonHistory.current();
        if(here==null || !here.scanned || !here.occupied || DungeonManager.isInBoss()) return "Stand in a loaded dungeon room.";
        local(0);
        var base=custom.values().stream().filter(d->key(d.name()).equals(k)).findFirst().orElse(null);
        if(addSignature) {
            if(base==null) base=CORES.values().stream().filter(Objects::nonNull).filter(d->key(d.name()).equals(k)).findFirst().orElse(null);
            if(base==null) return "Unknown room. Save a new room first.";
        } else {
            if(base!=null || CORES.values().stream().filter(Objects::nonNull).anyMatch(d->key(d.name()).equals(k)))
                return "Room already exists. Choose Add signature instead.";
            base=new Definition(name,type.toUpperCase(Locale.ROOT),"1x1",secrets,0,0,0,new int[0],miniboss?"miniboss":"mob");
        }
        var ids=new LinkedHashSet<Integer>();
        for(int id:base.cores()) ids.add(id);
        int previous=ids.size();
        for(var tile:DungeonMap.layout.cells) if(tile.leader==here.leader && tile.occupied) {
            if(tile.definition!=null && !key(tile.definition.name()).equals(k))
                return "Already assigned to "+tile.definition.name()+".";
            ids.add(tile.core);
        }
        if(ids.size()==previous) return "This signature is already saved.";
        var d=new Definition(base.name(),base.type(),ids.size()>1 && base.shape().equals("1x1")?"custom":base.shape(),
            base.maxSecrets(),base.crypts(),base.trappedChests(),base.rating(),ids.stream().mapToInt(Integer::intValue).toArray(),base.clear());
        if(!valid(d)) return "Invalid room data.";
        for(int id:ids) custom.put(id,d);
        persist();
        return "Saved "+name+" · "+ids.size()+" signatures.";
    }
    private static void persist() {
        UnsClient.STATS.setTextOption(KEY,JSON.toJson(new LinkedHashSet<>(custom.values())));
        UnsClient.STATS.save();reidentify();
    }
}
