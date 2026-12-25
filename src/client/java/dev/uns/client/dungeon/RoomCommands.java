package dev.uns.client.dungeon;

import com.google.gson.Gson;
import com.google.gson.JsonParseException;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import dev.uns.client.UnsClient;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import java.util.*;

import static dev.uns.client.dungeon.DungeonRun.local;

/** Personal markers are saved relative to the room so they work in every rotation. */
public final class RoomCommands {
    private static final Gson GSON=new Gson();
    private RoomCommands() {}
    public static com.mojang.brigadier.builder.LiteralArgumentBuilder<net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource> command() {
        var commands=ClientCommands.literal("secrets");
        for(var action:List.of("found","missing")) commands.then(ClientCommands.literal(action)
            .then(ClientCommands.argument("index",IntegerArgumentType.integer(1,99))
                .executes(ctx->mark(IntegerArgumentType.getInteger(ctx,"index"),action.equals("found")))));
        commands.then(ClientCommands.literal("reset").executes(ctx->mark(0,false)));
        commands.then(ClientCommands.literal("pos").executes(ctx->position(false)));
        commands.then(ClientCommands.literal("target").executes(ctx->position(true)));
        commands.then(ClientCommands.literal("add").then(ClientCommands.argument("label",StringArgumentType.greedyString())
            .executes(ctx->edit(null,StringArgumentType.getString(ctx,"label")))));
        commands.then(ClientCommands.literal("remove").executes(ctx->edit(null,null)));
        for(String action:List.of("addRelative","removeRelative")) {
            var z=ClientCommands.argument("z",IntegerArgumentType.integer(0,127));
            if(action.startsWith("add")) z.then(ClientCommands.argument("label",StringArgumentType.greedyString()).executes(ctx->
                edit(new BlockPos(IntegerArgumentType.getInteger(ctx,"x"),IntegerArgumentType.getInteger(ctx,"y"),
                    IntegerArgumentType.getInteger(ctx,"z")),StringArgumentType.getString(ctx,"label"))));
            else z.executes(ctx->edit(new BlockPos(IntegerArgumentType.getInteger(ctx,"x"),IntegerArgumentType.getInteger(ctx,"y"),
                    IntegerArgumentType.getInteger(ctx,"z")),null));
            commands.then(ClientCommands.literal(action).then(ClientCommands.argument("x",IntegerArgumentType.integer(0,127))
                .then(ClientCommands.argument("y",IntegerArgumentType.integer(0,255)).then(z))));
        }
        return commands;
    }
    private static Room current() {
        Room r=DungeonManager.getCurrentRoom();
        if(r==null) local("Stand in a matched dungeon room first.");
        return r;
    }
    public static String coordinates() {
        var room=DungeonManager.getCurrentRoom();
        if(room==null) return "Stand in a matched dungeon room.";
        var mc=Minecraft.getInstance();
        var here=room.actualToRelative(mc.player.blockPosition());
        String target=mc.hitResult instanceof BlockHitResult hit && hit.getType()==HitResult.Type.BLOCK?
            room.actualToRelative(hit.getBlockPos()).toShortString():"none";
        return room.name+" · Player "+here.toShortString()+" · Target "+target;
    }
    public static String pin(String coords,String name) {
        if(name!=null && (name.isBlank() || name.length()>64)) return "Enter a label up to 64 characters.";
        BlockPos pos=null;
        if(!coords.isBlank()) {
            String[] fields=coords.split("[,\\s]+");
            if(fields.length!=3) return "Enter X Y Z or leave the position blank.";
            try {
                pos=new BlockPos(Integer.parseInt(fields[0]),Integer.parseInt(fields[1]),Integer.parseInt(fields[2]));
            } catch(NumberFormatException e) {return "Use three whole numbers for X Y Z.";}
            if(pos.getX()<0 || pos.getX()>127 || pos.getY()<0 || pos.getY()>255 || pos.getZ()<0 || pos.getZ()>127)
                return "Use X and Z from 0 to 127 and Y from 0 to 255.";
        }
        if(edit(pos,name)==0) return "Check the room and selected position.";
        return name==null?"Marker removed.":"Saved marker · "+name;
    }
    public static String progress(int index,boolean found) {
        if(mark(index,found)==0) return "Check the current room and secret number.";
        return index==0?"Room markers reset.":"Secret "+index+(found?" marked found.":" marked missing.");
    }
    private static int mark(int index,boolean found) {
        var room=current();
        if(room==null) return 0;
        if(index>room.count) {local("This room has "+room.count+" secrets.");return 0;}
        if(index==0) {room.found.clear();room.clicked.clear();}
        else if(found) room.found.add(index);
        else {
            room.found.remove(index);
            for(var p:room.secrets) if(p.index()==index) room.clicked.remove(room.relativeToActual(p.pos()));
        }
        local(room.name+" · "+room.found.size()+" hidden markers");return 1;
    }
    private static BlockPos coordinate(Room room,boolean target) {
        var mc=Minecraft.getInstance();
        if(!target) return room.actualToRelative(mc.player.blockPosition());
        if(mc.hitResult instanceof BlockHitResult hit && hit.getType()==HitResult.Type.BLOCK) return room.actualToRelative(hit.getBlockPos());
        local("Point at a block.");return null;
    }
    private static int position(boolean target) {
        Room room=current();
        if(room==null) return 0;
        var p=coordinate(room,target);
        if(p==null) return 0;
        local(room.name+" · "+room.direction+" · "+p.toShortString());return 1;
    }
    private record Pin(int x,int y,int z,String label) {}
    private static String key(Room room) {return "dungeons.pins."+room.getName();}
    static void read(Room room) {
        room.pins.clear();
        try {
            var data=GSON.fromJson(UnsClient.STATS.textOption(key(room),"[]"),Pin[].class);
            if(data!=null) for(var p:data) if(p!=null && p.label!=null && room.pins.size()<128)
                room.pins.put(new BlockPos(p.x,p.y,p.z),p.label);
        } catch(JsonParseException ignored) {local("Invalid custom waypoint data for "+room.name);}
    }
    private static int edit(BlockPos relative,String name) {
        Room room=current();
        if(room==null) return 0;
        var pos=relative==null?coordinate(room,true):relative;
        if(pos==null) return 0;
        if(name==null) {
            if(room.pins.remove(pos)==null) {local("No personal marker at "+pos.toShortString());return 0;}
        } else {
            if(name.isBlank() || name.length()>64 || room.pins.size()>=128) {local("Use a short label and up to 128 markers per room.");return 0;}
            room.pins.put(pos,name);
        }
        var pins=room.pins.entrySet().stream().map(e->new Pin(e.getKey().getX(),e.getKey().getY(),e.getKey().getZ(),e.getValue())).toList();
        UnsClient.STATS.setTextOption(key(room),GSON.toJson(pins));UnsClient.STATS.save();
        local(room.name+" · "+(name==null?"Removed":name)+" · "+pos.toShortString());return 1;
    }
}
