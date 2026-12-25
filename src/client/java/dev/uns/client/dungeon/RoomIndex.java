package dev.uns.client.dungeon;

import com.google.gson.Gson;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.zip.InflaterInputStream;

/** Skyblocker's packed room fingerprints. Match all four rotations, including multi-tile rooms. */
final class RoomIndex {
    private static final List<String> BLOCKS=List.of("", "stone","diorite","polished_diorite","andesite",
        "polished_andesite","grass_block","dirt","coarse_dirt","cobblestone","bedrock","oak_leaves",
        "gray_wool","double_stone_slab","mossy_cobblestone","clay","stone_bricks","mossy_stone_bricks",
        "chiseled_stone_bricks","gray_terracotta","cyan_terracotta","black_terracotta");
    private static final Gson GSON=new Gson();
    record Template(String id,Room.Data data,int[] blocks,List<BlockPos> tiles,int color) {}
    record Sample(BlockPos pos,int id) {}
    private static final org.slf4j.Logger LOG=org.slf4j.LoggerFactory.getLogger(RoomIndex.class);
    private static CompletableFuture<List<Template>> templates;
    static InputStream resource(String path) {
        return Objects.requireNonNull(RoomIndex.class.getResourceAsStream("/assets/uns/dungeons/"+path),path);
    }
    static <T> T json(String path,Class<T> type) {
        try(var r=new InputStreamReader(resource(path),StandardCharsets.UTF_8)) {return GSON.fromJson(r,type);}
        catch(IOException e) {throw new UncheckedIOException(e);}
    }
    static void start() {
        if(templates==null) templates=CompletableFuture.supplyAsync(RoomIndex::load).exceptionally(error->{
            LOG.error("Could not read dungeon rooms",error);return List.of();
        });
    }
    static List<Template> ready() {return templates==null?List.of():templates.getNow(List.of());}
    static List<Template> load() {
        List<Template> result=new ArrayList<>();
        try(var reader=new BufferedReader(new InputStreamReader(resource("rooms.txt"),StandardCharsets.UTF_8))) {
            for(String file:reader.lines().toList()) {
                try(var in=new DataInputStream(new InflaterInputStream(resource(file+".skeleton")))) {
                    // Fixed int[] stream header. Never deserialize objects from a resource pack.
                    if(in.readInt()!=0xaced0005 || in.readInt()!=0x75720002 || in.readShort()!=0x5b49)
                        throw new IOException("Unexpected room header "+file);
                    in.skipNBytes(13);
                    int n=in.readInt();
                    if(n<1 || n>500000) throw new IOException("Unexpected room size "+n);
                    int[] blocks=new int[n],counts=new int[16];
                    for(int i=0;i<n;i++) {
                        int v=blocks[i]=in.readInt();
                        int x=v>>>24,z=(v>>>8)&255;
                        if(x<128 && z<128 && x%32<31 && z%32<31) counts[x/32*4+z/32]++;
                    }
                    List<BlockPos> tiles=new ArrayList<>();
                    for(int i=0;i<16;i++) if(counts[i]>100) tiles.add(new BlockPos(i/4*32+15,0,i%4*32+15));
                    int color=switch(file.split("/")[1]) {
                        case "puzzle" -> 66;
                        case "miniboss" -> 74;
                        case "trap" -> 62;
                        default -> 63;
                    };
                    result.add(new Template(file.substring(file.lastIndexOf('/')+1),json(file+".json",Room.Data.class),blocks,tiles,color));
                }
            }
        } catch(IOException e) {throw new UncheckedIOException(e);}
        return result;
    }
    static BlockPos tile(BlockPos pos) {
        return new BlockPos(Math.floorDiv(pos.getX()+8,32)*32+7,0,Math.floorDiv(pos.getZ()+8,32)*32+7);
    }
    // Mix the walking layer with samples above and below it. Different passes resolve
    // mirrored rooms that share the same floor without guessing a waypoint direction.
    static BlockPos probe(BlockPos center,int y,int i,int pass) {
        int n=i+pass*997;
        int hash=n*0x9e3779b9;
        hash=(hash^(hash>>>16))*0x7feb352d;
        hash=(hash^(hash>>>15))*0x846ca68b;
        hash^=hash>>>16;
        int x=(hash&1023)%29-14,z=(hash>>>10&1023)%29-14;
        int height=i%2==0?y-4+(hash>>>20)%10:57+(hash>>>20)%39;
        return center.offset(x,height,z);
    }
    static List<Sample> scan(ClientLevel level,BlockPos center,BlockPos player,int pass) {
        List<Sample> samples=new ArrayList<>();
        // A bounded sample on the client thread. Do not read a ClientLevel on a worker.
        for(int i=0;i<1200;i++) {
            BlockPos p=probe(center,player.getY(),i,pass);
            if(!level.hasChunkAt(p)) continue;
            var state=level.getBlockState(p);
            if(state.isAir()) continue;
            int id=BLOCKS.indexOf(BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath());
            if(id>0) samples.add(new Sample(p,id));
            if(samples.size()==250) break;
        }
        return samples;
    }
    static Room match(List<Template> templates,BlockPos tile,List<Sample> samples) {
        if(samples.size()<12) return null;
        int best=0,second=0;
        Template selected=null;
        Room.Direction facing=null;
        BlockPos at=null;
        for(var template:templates) for(var local:template.tiles) for(var rotation:Room.Direction.values()) {
            int hits=0,misses=0;
            for(var sample:samples) {
                int dx=sample.pos.getX()-tile.getX(),dz=sample.pos.getZ()-tile.getZ();
                int x=local.getX()+switch(rotation) {case NW->dx;case NE->dz;case SE->-dx;case SW->-dz;};
                int z=local.getZ()+switch(rotation) {case NW->dz;case NE->-dx;case SE->-dz;case SW->dx;};
                int v=x<<24 | sample.pos.getY()<<16 | z<<8 | sample.id;
                if(Arrays.binarySearch(template.blocks,v)>=0) hits++;
                else if(++misses>Math.max(2,samples.size()/10)) break;
            }
            if(hits>best) {
                second=best;best=hits;selected=template;facing=rotation;
                at=tile.subtract(Room.rotate(local,rotation));
            } else second=Math.max(second,hits);
        }
        if(best<samples.size()*.9 || best-second<2) return null;
        return new Room(selected,at,facing);
    }
}
