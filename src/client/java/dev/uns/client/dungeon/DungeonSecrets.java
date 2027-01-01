package dev.uns.client.dungeon;

import static dev.uns.client.DungeonTools.*;
import static dev.uns.client.dungeon.DungeonManager.*;
import com.google.gson.JsonObject;
import java.util.*;
import java.util.regex.Pattern;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

final class DungeonSecrets {
    private static final Pattern COUNT=Pattern.compile("(\\d+)/(\\d+) Secrets?\\b");
    private static final Pattern SYNC=Pattern.compile("^Party > (?:\\[[^]]+] )*(\\w+): UNS-D ([-\\w]+) (-?\\d+) (-?\\d+) (N[WE]|S[WE]) (\\d+) (\\d+)$");
    private static final Map<String,String> TYPES=Map.ofEntries(
        Map.entry("chest","Chest"),Map.entry("item","Item"),Map.entry("bat","Bat"),Map.entry("key","RedstoneKey"),
        Map.entry("wither","Wither"),Map.entry("fairysoul","FairySoul"),Map.entry("lever","Lever"),
        Map.entry("superboom","Superboom"),Map.entry("entrance","Entrance"),Map.entry("prince","Prince"),
        Map.entry("stonk","Stonk"),Map.entry("aotv","Aotv"),Map.entry("pearl","Pearl"));
    static final Map<BlockPos,Room> matched=new LinkedHashMap<>();
    static final Map<String,Integer> contributions=new LinkedHashMap<>();
    private static final Set<String> attributed=new HashSet<>();
    private static void attribute(Room room,int index,String name) {
        if(index>0 && attributed.add(room.origin.asLong()+"/"+index)) contributions.merge(name,1,Integer::sum);
    }
    static Room current;
    private static BlockPos tile,lastClicked;
    private static long lastChime,lastShare,lastClick,roomChangedAt;
    private static int observed=-1,sharedCount;
    private static final Map<BlockPos,String> interactions=new LinkedHashMap<>();
    private static String raceKey="";
    private static List<Vec3> route=List.of();
    private static int next;
    static void reset() {
        SecretCompass.reset();
        contributions.clear();attributed.clear();
        matched.clear();interactions.clear();tile=lastClicked=null;lastShare=lastClick=lastChime=0;
        next=0;change(null);
    }
    private static void change(Room room) {
        if(current==room) return;
        for(var puzzle:DungeonPuzzle.ALL) puzzle.reset();
        if(room!=null) RoomCommands.read(room);
        current=room;observed=-1;sharedCount=0;lastClicked=null;roomChangedAt=System.nanoTime()/1_000_000L;
    }
    static void remember(Room room) {
        for(var local:room.template.tiles()) matched.put(RoomIndex.tile(room.relativeToActual(local)),room);
    }
    static boolean wantsRooms() {
        return group(68) || on("secretWaypoints.enableRoomMatching") || DungeonMap.enabled();
    }
    static void tick(Minecraft mc) {
        if(isInBoss() || API.getCompleted()) {change(null);return;}
        var player=mc.player.blockPosition();
        BlockPos here=RoomIndex.tile(player);
        if(!here.equals(tile) || current==null) {
            tile=here;
            Room room=matched.get(here);
            if(room==null && ticks%10==1 && !RoomIndex.ready().isEmpty() && wantsRooms()) {
                room=RoomIndex.match(RoomIndex.ready(),here,RoomIndex.scan(mc.level,here,player,ticks/10));
                if(room!=null) remember(room);
            }
            if(room!=current) {
                change(room);
                if(room!=null && !room.announced) {room.announced=true;publish(0);}
            }
        }
    }
    static void interact(BlockPos p) {
        if(isInBoss()) return;
        var b=Minecraft.getInstance().level.getBlockState(p);
        String type=b.is(Blocks.CHEST)?"chest":b.is(Blocks.TRAPPED_CHEST)?"trapped":
            b.is(Blocks.LEVER)?"lever":b.is(Blocks.PLAYER_HEAD) || b.is(Blocks.PLAYER_WALL_HEAD)?"wither":null;
        if(type==null) return;
        lastClicked=p.immutable();lastClick=System.currentTimeMillis();
        if(interactions.put(lastClicked,type)==null && !(type.equals("lever") && current!=null && current.getName().equals("water-puzzle"))) ring();
        if(current!=null) current.clicked.add(lastClicked);
    }
    private static final Set<String> DROPS=Set.of("DEFUSE_KIT","DUNGEON_CHEST_KEY","DUNGEON_DECOY","DUNGEON_TRAP",
        "INFLATABLE_JERRY","POTION_HEALING;8","SPIRIT_LEAP","TRAINING_WEIGHTS","TREASURE_TALISMAN");
    private static void ring() {
        long now=System.currentTimeMillis();
        if(on("secretChime") && now-lastChime>600) {lastChime=now;chime();}
    }
    static void pickup(net.minecraft.world.entity.Entity e) {
        var p=Minecraft.getInstance().player;
        if(!active() || !on("secretChime") || isInBoss() || p==null || e.distanceToSqr(p)>36) return;
        if(e instanceof net.minecraft.world.entity.item.ItemEntity item && DROPS.contains(id(item.getItem())) ||
            e instanceof net.minecraft.world.entity.ambient.Bat bat && bat.isDeadOrDying()) ring();
    }
    static void locked() {if(lastClicked!=null) interactions.put(lastClicked,"locked");}
    static int count(Room r) {return r==current?Math.max(Math.max(0,observed),Math.max(sharedCount,r.found.size())):r.found.size();}
    static void actionBar(String line) {
        if(current==null) return;
        var m=COUNT.matcher(line);
        if(!m.find()) return;
        int found=Integer.parseInt(m.group(1)),total=Integer.parseInt(m.group(2));
        var player=Minecraft.getInstance().player;
        boolean inRoom=player!=null && matched.get(RoomIndex.tile(player.blockPosition()))==current;
        if(!SecretCountRules.accept(found,total,current.count,System.nanoTime()/1_000_000L-roomChangedAt,inRoom))return;
        if((observed>=0 && found>observed) || observed<0 && found>0 && lastClicked!=null) {
            var now=System.currentTimeMillis();
            var point=lastClicked!=null && now-lastClick<2500?Vec3.atCenterOf(lastClicked):Minecraft.getInstance().player.position();
            Room.Secret best=null;
            double distance=12*12;
            for(var secret:current.secrets) {
                if(secret.index()==0 || current.found.contains(secret.index()) ||
                    !Set.of("chest","item","bat","wither","key","lever").contains(secret.category())) continue;
                double d=Vec3.atCenterOf(current.relativeToActual(secret.pos())).distanceToSqr(point);
                if(d<distance) {distance=d;best=secret;}
            }
            if(best!=null) {
                current.found.add(best.index());
                if(distance<36 && (lastClicked==null || now-lastClick<2500))
                    attribute(current,best.index(),Minecraft.getInstance().player.getGameProfile().name());
            }
            ring();
            observed=found;publish(best==null?0:best.index());lastClicked=null;
        }
        observed=found;
        if(found==total) for(var s:current.secrets) if(s.index()>0) current.found.add(s.index());
    }
    private static void publish(int index) {
        if(!on("syncSend") || System.currentTimeMillis()-lastShare<1200) return;
        lastShare=System.currentTimeMillis();
        party("UNS-D "+current.getName()+" "+current.origin.getX()+" "+current.origin.getZ()+" "+current.direction+" "+count(current)+" "+index);
    }
    static boolean receive(String s) {
        if(!s.contains("UNS-D ") || (!on("secretSync.receiveRoomMatch") && !on("secretSync.receiveRoomSecretCount") && !on("secretSync.hideReceivedWaypoints"))) return false;
        var m=SYNC.matcher(s);
        if(!m.matches()) return false;
        var mc=Minecraft.getInstance();
        if(API.getTeammates().stream().noneMatch(p->p.getName().equalsIgnoreCase(m.group(1)))) return false;
        try {
            var template=RoomIndex.ready().stream().filter(t->t.id().equals(m.group(2))).findFirst().orElse(null);
            if(template==null) return false;
            var origin=new BlockPos(Integer.parseInt(m.group(3)),0,Integer.parseInt(m.group(4)));
            var direction=Room.Direction.valueOf(m.group(5));
            var incoming=new Room(template,origin,direction);
            var cell=incoming.relativeToActual(template.tiles().getFirst());
            if(!cell.equals(RoomIndex.tile(cell)) || cell.distSqr(RoomIndex.tile(mc.player.blockPosition()))>320*320) return false;
            var r=matched.get(cell);
            if(r==null && on("secretSync.receiveRoomMatch")) {r=incoming;r.announced=true;remember(r);if(tile!=null && current==null) change(matched.get(tile));}
            if(r==null || !r.origin.equals(origin) || r.direction!=direction || !r.getName().equals(template.id())) return false;
            int n=Integer.parseInt(m.group(6)),index=Integer.parseInt(m.group(7));
            if(n>r.count || index>r.count) return false;
            if(on("secretSync.receiveRoomSecretCount")) attribute(r,index,m.group(1));
            if(r==current && on("secretSync.receiveRoomSecretCount")) sharedCount=Math.max(sharedCount,n);
            if(on("secretSync.hideReceivedWaypoints") && index>0) r.found.add(index);
            return true;
        } catch(NumberFormatException ignored) {return false;}
    }
    static void marker(BlockPos p,String label,int color,int style,boolean adaptive) {
        Vec3 center=Vec3.atCenterOf(p);
        if(style!=2) {
            double size=adaptive?Math.clamp(center.distanceTo(Minecraft.getInstance().player.position())/14,.6,1.4):1;
            var box=AABB.ofSize(center,size,size,size);
            if(style==0) Gizmos.cuboid(box,GizmoStyle.fill(color&0xffffff|0x48000000)).setAlwaysOnTop();
            Gizmos.cuboid(box,GizmoStyle.stroke(color,2)).setAlwaysOnTop();
        }
        if(!label.isBlank()) PrimitiveCollector.label(label,center.add(0,.8,0),color,true);
    }
    static int tint(String kind) {
        return switch(kind) {
            case "chest" -> 0xff55ff55;
            case "wither","fairysoul" -> 0xffff55ff;
            case "item","aotv","pearl" -> 0xff55ffff;
            case "superboom","bat" -> 0xffff5555;
            case "lever","key" -> 0xffffff55;
            default -> 0xffffaa55;
        };
    }
    static void draw() {
        var mc=Minecraft.getInstance();
        DungeonDoors.draw();
        if(on("clickedBlocks")) interactions.forEach((p,k)->{
            if(RoomIndex.tile(p).equals(tile)) {
                int c=on("randomClicked")?0xff000000|(p.hashCode()*0x7f4a7c15&0xffffff):
                    color("clicked."+k,switch(k){case "locked"->2;case "wither"->8;case "lever"->1;default->5;});
                marker(p,on("clickedText")?k.equals("locked")?"Locked":"Clicked":"",c,1,false);
            }
        });
        boolean tracking=SecretCompass.draw();
        if(current==null || !on("secretWaypoints.enableSecretWaypoints")) return;
        double closest=Double.MAX_VALUE;Vec3 target=null;
        int style=number("waypointStyle",0,3);
        if(on("customPins")) current.pins.forEach((pos,name)->marker(current.relativeToActual(pos),name,0xff9fb6ff,style,false));
        for(var s:current.secrets) {
            if(current.found.contains(s.index()) || !on("secretWaypoints.enable"+TYPES.getOrDefault(s.category(),"Default")+"Waypoints")) continue;
            var p=current.relativeToActual(s.pos());
            if(current.clicked.contains(p) && !"locked".equals(interactions.get(p))) continue;
            marker(p,on("secretWaypoints.showSecretText") || style==2?s.secretName():"",tint(s.category()),style,on("secretWaypoints.adaptiveBoxSize"));
            double d=mc.player.position().distanceToSqr(Vec3.atCenterOf(p));
            if(d<closest && s.index()>0 && !s.category().equals("entrance")) {closest=d;target=Vec3.atCenterOf(p);}
        }
        if(!tracking && target!=null && on("secretTracer")) DRAW.submitLineFromCursor(target,new float[]{1,.9f,.2f},.8f,1.5f);
    }

    static void race() {
        if(!on("raceGuide")) return;
        String race=List.of("precursor_ruins","giant_mushroom","crystal_core").get(number("race",0,3));
        String rules=List.of("nothing","no_abilities","no_pearls","anything").get(number("mode",0,4))+":"+ (number("return",0,2)==0?"no_return":"return");
        if(!raceKey.equals(race+rules)) {
            var points=RoomIndex.json("races.json",JsonObject.class).getAsJsonObject("data").getAsJsonObject(race).getAsJsonObject(rules).getAsJsonArray("locations");
            List<Vec3> list=new ArrayList<>();
            for(var p:points) {
                String[] xyz=p.getAsString().split(":");
                list.add(new Vec3(Double.parseDouble(xyz[0]),Double.parseDouble(xyz[1]),Double.parseDouble(xyz[2])));
            }
            raceKey=race+rules;route=list;next=0;
        }
        var from=Minecraft.getInstance().player.position();
        if(route.isEmpty()) return;
        if(next==route.size() && from.closerThan(route.getFirst(),6)) next=0;
        while(next<route.size() && from.closerThan(route.get(next),4)) next++;
        for(int i=next;i<Math.min(route.size(),next+number("lookAhead",2,12)+1);i++) {
            Vec3 p=route.get(i);
            int c=on("rainbowRace")?java.awt.Color.HSBtoRGB(i*.11f,.8f,1):color("raceColor",4);
            Gizmos.cuboid(AABB.ofSize(p,.6,.6,.6),GizmoStyle.stroke(c,2)).setAlwaysOnTop();
            if(i>0) Gizmos.line(route.get(i-1),p,c,3).setAlwaysOnTop();
        }
    }
}
