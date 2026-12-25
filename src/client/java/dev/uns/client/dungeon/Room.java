package dev.uns.client.dungeon;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
import java.util.*;
import java.util.regex.Pattern;

/** A match has a single origin and rotation, shared by every segment and solver. */
final class Room {
    enum Direction { NW, NE, SE, SW }
    record Secret(String secretName,String category,int x,int y,int z) {
        BlockPos pos() {return new BlockPos(x,y,z);}
        int index() {
            var m=NUMBER.matcher(secretName);
            return m.find()?Integer.parseInt(m.group()):0;
        }
    }
    record Data(JsonObject info,List<Secret> secrets) {}
    private static final Pattern NUMBER=Pattern.compile("^\\d+");
    final RoomIndex.Template template;
    final BlockPos origin;
    final Direction direction;
    final List<Secret> secrets;
    final Map<BlockPos,String> pins=new LinkedHashMap<>();
    final Set<Integer> found=new HashSet<>();
    final Set<BlockPos> clicked=new HashSet<>();
    final String name;
    final int count;
    boolean announced;
    Room(RoomIndex.Template template,BlockPos origin,Direction direction) {
        this.template=template;this.origin=origin;this.direction=direction;
        var data=template.data();
        secrets=data.secrets()==null?List.of():data.secrets();
        name=data.info()!=null && data.info().has("name")?data.info().get("name").getAsString():getName();
        count=secrets.stream().mapToInt(Secret::index).max().orElse(0);
    }
    Direction getDirection() {return direction;}
    String getName() {return template.id();}
    boolean isMatched() {return true;}
    // The origin is the corner block. Integer coordinates must rotate about its centre.
    BlockPos actualToRelative(BlockPos pos) {
        int x=pos.getX()-origin.getX(),z=pos.getZ()-origin.getZ(),y=pos.getY();
        return switch(direction) {
            case NW -> new BlockPos(x,y,z);
            case NE -> new BlockPos(z,y,-x);
            case SE -> new BlockPos(-x,y,-z);
            case SW -> new BlockPos(-z,y,x);
        };
    }
    BlockPos relativeToActual(BlockPos pos) {
        return origin.offset(rotate(pos,direction));
    }
    static BlockPos rotate(BlockPos pos,Direction direction) {
        int x=pos.getX(),y=pos.getY(),z=pos.getZ();
        return switch(direction) {
            case NW -> pos;
            case NE -> new BlockPos(-z,y,x);
            case SE -> new BlockPos(-x,y,-z);
            case SW -> new BlockPos(z,y,-x);
        };
    }
    Vec3 relativeToActual(Vec3 pos) {
        double x=pos.x-.5,z=pos.z-.5;
        return Vec3.atBottomCenterOf(origin).add(switch(direction) {
            case NW -> new Vec3(x,pos.y,z);
            case NE -> new Vec3(-z,pos.y,x);
            case SE -> new Vec3(-x,pos.y,-z);
            case SW -> new Vec3(z,pos.y,-x);
        });
    }
    Vec3 actualToRelative(Vec3 pos) {
        double x=pos.x-origin.getX()-.5,z=pos.z-origin.getZ()-.5;
        return switch(direction) {
            case NW -> new Vec3(x+.5,pos.y,z+.5);
            case NE -> new Vec3(z+.5,pos.y,.5-x);
            case SE -> new Vec3(.5-x,pos.y,.5-z);
            case SW -> new Vec3(.5-z,pos.y,x+.5);
        };
    }
}
