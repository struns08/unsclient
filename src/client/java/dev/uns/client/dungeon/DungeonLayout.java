package dev.uns.client.dungeon;

import java.util.*;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.status.ChunkStatus;

/** Room identity comes from loaded blocks. Visiting and clearing a room are separate events. */
final class DungeonLayout {
    static final int WIDTH=6, FIRST=-185, STRIDE=32;
    private static final int EMPTY="0".repeat(129).hashCode();
    static final Map<Integer,Definition> CORES=index();

    record Definition(String name,String type,String shape,int maxSecrets,int crypts,int trappedChests,double rating,int[] cores,String clear) {
        int color() {
            return switch(type) {
                case "ENTRANCE" -> 30;
                case "FAIRY" -> 82;
                case "BLOOD" -> 18;
                case "CHAMPION" -> 74;
                case "PUZZLE" -> 66;
                case "TRAP" -> 62;
                default -> 63;
            };
        }
    }

    private static Map<Integer,Definition> index() {
        Map<Integer,Definition> result=new HashMap<>();
        for(var room:RoomIndex.json("room-cores.json",Definition[].class)) for(int core:room.cores) {
            // One column occurs in both Ice Fill and Withermancer. Use the full template there.
            if(result.containsKey(core) && result.get(core)!=room) result.put(core,null);
            else result.put(core,room);
        }
        return result;
    }

    static final class Cell {
        final int col,row;
        final BlockPos center;
        Definition definition;
        Room room;
        boolean visited,occupied,scanned,mimic,silhouette,eastLocked,southLocked,eastLink,southLink;
        private boolean eastChecked,southChecked;
        Cell leader=this;
        int core;
        int firstClear;
        int count;
        int index() {return row*WIDTH+col;}
        int crypts() {return definition==null?0:definition.crypts;}
        double rating() {return definition==null?0:DungeonCatalog.rating(definition);}
        String title() {return definition!=null?definition.name:name().isBlank()?"Unknown":name();}
        int found() {return checkmark==30 && color()!=30?total():Math.max(count,room==null?0:DungeonSecrets.count(room));}
        int serverColor,checkmark,eastDoor,southDoor;
        private int retry,attempts;
        private CompletableFuture<Room> pending;

        Cell(int col,int row) {
            this.col=col;this.row=row;
            center=new BlockPos(FIRST+col*STRIDE,0,FIRST+row*STRIDE);
        }
        boolean known() {return occupied || serverColor!=0 || room!=null;}
        String name() {return room!=null?room.name:definition!=null?definition.name:"";}
        int total() {return definition!=null?definition.maxSecrets:room!=null?room.count:0;}
        int color() {
            if(serverColor!=0) return serverColor;
            if(definition!=null) return definition.color();
            return room==null?63:room.template.color();
        }
        int tint(int rgb) {
            if(visited || !dev.uns.client.DungeonTools.on("darkenUnexplored")) return rgb;
            // Dim RGB by a quarter without blending against the unknown-room question mark.
            return 0xff000000 | ((rgb>>16&255)*3/4<<16) | ((rgb>>8&255)*3/4<<8) | (rgb&255)*3/4;
        }
        boolean joins(Cell other) {
            if(other==null) return false;
            if(room!=null && other.room!=null && room==other.room) return true;
            if(row==other.row && (col<other.col?eastLink:other.eastLink) ||
                col==other.col && (row<other.row?southLink:other.southLink)) return true;
            return definition!=null && definition==other.definition && !"1x1".equals(definition.shape);
        }
        void identify(int column) {
            core=column;scanned=true;
            occupied=column!=EMPTY;
            definition=DungeonCatalog.local(column);
            if(definition==null) definition=CORES.get(column);
        }
        void server(int side,int middle) {
            if(side==85) {silhouette=true;return;}
            switch(side) {
                case 18,30,62,63,66,74,82 -> {serverColor=side;visited=true;}
                default -> {return;} // Empty space, grey silhouettes and locked rooms.
            }
            checkmark=middle!=side && (middle==30 || middle==34 || middle==18)?middle:0;
        }
    }

    final Cell[] cells=new Cell[WIDTH*WIDTH];
    DungeonLayout() {
        for(int i=0;i<cells.length;i++) cells[i]=new Cell(i%WIDTH,i/WIDTH);
    }
    Cell cell(int x,int z) {
        return x<0 || z<0 || x>=WIDTH || z>=WIDTH?null:cells[z*WIDTH+x];
    }
    void visit(BlockPos pos) {
        var center=RoomIndex.tile(pos);
        var tile=cell((center.getX()-FIRST)/STRIDE,(center.getZ()-FIRST)/STRIDE);
        if(tile!=null) tile.visited=true;
    }
    boolean hasRooms() {
        for(var tile:cells) if(tile.known()) return true;
        return false;
    }

    // Odin 26.3 column format. All reads stay on the client thread and only touch loaded chunks.
    static int column(LevelChunk chunk,BlockPos center) {
        var pos=center.mutable();
        var signature=new StringBuilder(1024);
        boolean roof=false;
        int bedrock=0;
        for(int y=140;y>=12;y--) {
            var state=chunk.getBlockState(pos.setY(y));
            if(!roof && (state.isAir() || state.is(Blocks.GOLD_BLOCK))) {signature.append('0');continue;}
            roof=true;
            if(y<69 && bedrock>=2 && state.isAir()) {
                signature.append("0".repeat(y-11));break;
            }
            bedrock=state.is(Blocks.BEDROCK)?bedrock+1:0;
            if(!state.is(Blocks.OAK_PLANKS) && !state.is(Blocks.CHEST) && !state.is(Blocks.TRAPPED_CHEST))
                signature.append(state.getBlock());
        }
        return signature.toString().hashCode();
    }
    static LevelChunk loaded(ClientLevel level,BlockPos p) {
        return level.getChunkSource().getChunk(p.getX()>>4,p.getZ()>>4,ChunkStatus.FULL,false);
    }
    void scan(ClientLevel level,int tick) {
        // At most 36 columns on entry. Absent chunks are picked up on subsequent ticks.
        int budget=2;
        for(var c:cells) {
            if(!DungeonMap.inside(c)) continue;
            if(c.pending!=null && c.pending.isDone()) {
                Room result=c.pending.getNow(null);
                c.pending=null;
                if(result!=null && c.room==null && fits(result)) DungeonSecrets.remember(result);
                c.room=DungeonSecrets.matched.get(c.center);
            }
            if(c.definition!=null || c.pending!=null || tick<c.retry || (c.scanned && c.room!=null)) continue;
            var chunk=loaded(level,c.center);
            if(chunk==null) continue;
            c.identify(column(chunk,c.center));
            if(c.definition!=null) continue;
            if(!c.occupied) {c.retry=tick+40;continue;}
            c.retry=tick+5;
            // Unknown/ambiguous columns get the existing rotation-aware matcher. Never read
            // a level from its worker or publish scan results to party chat.
            var templates=RoomIndex.ready();
            if(templates.isEmpty() || budget==0) continue;
            budget--;
            var samples=RoomIndex.scan(level,c.center,c.center.atY(69),c.attempts++);
            c.retry=tick+Math.min(200,20*c.attempts);
            if(samples.size()>=40) c.pending=CompletableFuture.supplyAsync(()->RoomIndex.match(templates,c.center,samples));
        }
        if(tick%5==1) for(var c:cells) {
            if(!c.known()) continue;
            if(!c.eastChecked || c.eastDoor==119 || c.eastDoor==18) door(level,c,cell(c.col+1,c.row),true);
            if(!c.southChecked || c.southDoor==119 || c.southDoor==18) door(level,c,cell(c.col,c.row+1),false);
        }
    }
    private boolean fits(Room match) {
        for(var segment:match.template.tiles()) {
            BlockPos p=match.relativeToActual(segment);
            if(p.getX()<FIRST || p.getZ()<FIRST || p.getX()>FIRST+5*STRIDE || p.getZ()>FIRST+5*STRIDE
                || DungeonSecrets.matched.containsKey(p)) return false;
        }
        return true;
    }
    private static void door(ClientLevel level,Cell a,Cell b,boolean east) {
        if(b==null || a.joins(b)) return;
        var mid=a.center.offset(east?16:0,69,east?0:16);
        var chunk=loaded(level,mid);
        if(chunk==null) return;
        var state=chunk.getBlockState(mid);
        int code=0;
        if(state.is(Blocks.COAL_BLOCK)) code=119;
        else if(state.is(Blocks.DYED_TERRACOTTA.red())) code=18;
        else if(b.known()) {
            // Open passages have a low roof. Entrance doors can be flush with the room.
            var p=mid.mutable();
            int y=140;
            while(y>=69) {
                var block=chunk.getBlockState(p.setY(y));
                if(!block.isAir() && !block.is(Blocks.GOLD_BLOCK)) break;
                y--;
            }
            boolean entrance=a.color()==30 || b.color()==30;
            if(y>=69 && y<85 || entrance && !chunk.getBlockState(mid.atY(76)).isAir()) code=entrance?30:63;
        }
        if(east) {
            a.eastChecked=b.known();a.eastLocked|=code==119;
            if(code!=0 || a.eastDoor==119 || a.eastDoor==18) a.eastDoor=code;
        } else {
            a.southChecked=b.known();a.southLocked|=code==119;
            if(code!=0 || a.southDoor==119 || a.southDoor==18) a.southDoor=code;
        }
    }
    void refresh() {
        for(var tile:cells) {
            tile.room=DungeonSecrets.matched.get(tile.center);
            if(tile.room!=null) tile.count=Math.max(tile.count,DungeonSecrets.count(tile.room));
            tile.leader=tile;
        }
        shareVisits();
        for(var tile:cells) if(tile!=tile.leader) {
            if(tile.checkmark!=0) tile.leader.checkmark=tile.checkmark;
            if(tile.firstClear!=0) tile.leader.firstClear=tile.firstClear;
            tile.leader.count=Math.max(tile.leader.count,tile.count);
        }
    }
    boolean complete() {
        int known=0;
        for(var tile:cells) {
            if(!DungeonMap.inside(tile)) continue;
            if(!tile.scanned || tile.pending!=null || tile.silhouette && !tile.known()) return false;
            if(tile.known()) {
                if(tile.definition==null && tile.room==null && tile.leader.definition==null && tile.leader.room==null) return false;
                known++;
            }
        }
        return known>=4;
    }
    void shareVisits() {
        // Rooms can span up to four tiles, including an L that bends back on itself.
        for(int pass=0;pass<3;pass++) {
            boolean changed=false;
            for(var c:cells) {
                changed|=share(c,cell(c.col+1,c.row));
                changed|=share(c,cell(c.col,c.row+1));
            }
            if(!changed) return;
        }
    }
    private static boolean share(Cell a,Cell b) {
        if(!a.joins(b) || a.visited==b.visited && a.leader==b.leader) return false;
        a.visited=b.visited=a.visited || b.visited;
        var left=a.leader;var right=b.leader;
        int l=(left.definition==null?36:0)+(left.room==null?36:0)+left.index();
        int r=(right.definition==null?36:0)+(right.room==null?36:0)+right.index();
        a.leader=b.leader=l<r?left:right;
        return true;
    }
}
