package dev.uns.client;

import java.util.ArrayDeque;
import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.protocol.game.ClientboundLevelParticlesPacket;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector4f;
import tech.thatgravyboat.skyblockapi.api.events.base.Subscription;
import tech.thatgravyboat.skyblockapi.api.events.level.BlockChangeEvent;
import tech.thatgravyboat.skyblockapi.api.location.LocationAPI;
import tech.thatgravyboat.skyblockapi.api.location.SkyBlockIsland;

/** Lock-particle tracking adapted from Skyblocker's Crystal Hollows chest helper. */
public final class TreasureChestSolver {
    private record Sample(Vec3 pos,BlockPos chest,long time) {}
    private record Pending(Vec3 player,long time) {}
    private record Recent(BlockPos chest,long time) {}
    private record Point(float x,float y) {}
    private static final long PARTICLE_LIFETIME=350_000_000L,CHEST_LIFETIME=60_000_000_000L;
    private static final long MATCH_WINDOW=1_500_000_000L;
    private static final ArrayDeque<Sample> samples=new ArrayDeque<>();
    private static final ArrayDeque<Pending> pending=new ArrayDeque<>();
    private static final ArrayDeque<Recent> recent=new ArrayDeque<>();
    private static final Map<BlockPos,Long> chests=new LinkedHashMap<>();
    private static Object world;
    private TreasureChestSolver() {}

    static void init() {
        tech.thatgravyboat.skyblockapi.api.SkyBlockAPI.getEventBus().register(new TreasureChestSolver());
    }
    private static boolean active(Minecraft client) {
        return UnsClient.STATS.flag("treasureChestSolver",false) && client.player!=null && client.level!=null
            && SkyblockContext.onSkyblock(client) && LocationAPI.INSTANCE.getIsland()==SkyBlockIsland.CRYSTAL_HOLLOWS;
    }
    private static BlockPos aimedChest(Minecraft client) {
        if(!(client.hitResult instanceof BlockHitResult hit) || client.level==null
                || !client.level.getBlockState(hit.getBlockPos()).is(Blocks.CHEST)) return null;
        return hit.getBlockPos();
    }
    private static void clear() {samples.clear();pending.clear();recent.clear();chests.clear();}
    private static void prune(long now) {
        while(!samples.isEmpty() && now-samples.peekFirst().time()>PARTICLE_LIFETIME) samples.removeFirst();
        while(!pending.isEmpty() && now-pending.peekFirst().time()>MATCH_WINDOW) pending.removeFirst();
        while(!recent.isEmpty() && now-recent.peekFirst().time()>MATCH_WINDOW) recent.removeFirst();
        chests.entrySet().removeIf(e->now-e.getValue()>=CHEST_LIFETIME);
    }
    static void tick(Minecraft client) {
        if(world!=client.level) {clear();world=client.level;}
        if(!active(client)) {clear();return;}
        prune(System.nanoTime());
    }
    static void chat(String message) {
        var client=Minecraft.getInstance();
        if(!active(client) || !message.replaceAll("§.","").strip().equals("You uncovered a treasure chest!")) return;
        long now=System.nanoTime();prune(now);
        // The block update and the announcement can arrive in either order.
        for(var it=recent.descendingIterator();it.hasNext();) {
            Recent candidate=it.next();
            if(candidate.chest().distToCenterSqr(client.player.position())<=100 && !chests.containsKey(candidate.chest())) {
                chests.put(candidate.chest(),candidate.time());it.remove();return;
            }
        }
        if(pending.size()>=8) pending.removeFirst();
        pending.addLast(new Pending(client.player.position(),now));
    }
    @Subscription
    private void blockChanged(BlockChangeEvent event) {
        var client=Minecraft.getInstance();
        if(!active(client)) return;
        if(world!=client.level) {clear();world=client.level;}
        BlockPos pos=event.getPos().immutable();
        if(!event.getState().is(Blocks.CHEST)) {
            chests.remove(pos);
            samples.removeIf(sample->sample.chest().equals(pos));
            recent.removeIf(entry->entry.chest().equals(pos));
            return;
        }
        if(pos.distToCenterSqr(client.player.position())>100 || chests.containsKey(pos)) return;
        long now=System.nanoTime();prune(now);
        for(var it=pending.iterator();it.hasNext();) {
            Pending entry=it.next();
            if(pos.distToCenterSqr(entry.player())<=100) {
                chests.put(pos,entry.time());it.remove();return;
            }
        }
        if(recent.size()>=16) recent.removeFirst();
        recent.addLast(new Recent(pos,now));
    }
    public static void particle(ClientboundLevelParticlesPacket packet) {
        if(packet.particle().getType()!=ParticleTypes.CRIT) return;
        var client=Minecraft.getInstance();
        if(!active(client)) return;
        Vec3 pos=new Vec3(packet.x(),packet.y(),packet.z());
        BlockPos chest=aimedChest(client);
        if(chest==null || !pos.closerThan(Vec3.atCenterOf(chest),.8)) {
            chest=null;
            for(BlockPos candidate:chests.keySet())
                if(pos.closerThan(Vec3.atCenterOf(candidate),.8)) {chest=candidate;break;}
        }
        if(chest==null) return;
        long now=System.nanoTime();prune(now);
        if(samples.size()>=128) samples.removeFirst();
        samples.addLast(new Sample(pos,chest,now));
    }
    public static void sound(ClientboundSoundPacket packet) {
        if(samples.isEmpty()) return;
        var client=Minecraft.getInstance();
        BlockPos chest=aimedChest(client);
        if(chest==null) return;
        Vec3 soundPos=new Vec3(packet.getX(),packet.getY(),packet.getZ());
        if(!soundPos.closerThan(Vec3.atCenterOf(chest),5)) return;
        var sound=packet.getSound().value();
        if((sound.location().equals(SoundEvents.EXPERIENCE_ORB_PICKUP.location()) && packet.getPitch()==1f)
                || sound.location().equals(SoundEvents.VILLAGER_NO.location())
                || sound.location().equals(SoundEvents.CHEST_OPEN.location()))
            samples.removeIf(sample->sample.chest().equals(chest));
    }

    static void render(GuiGraphicsExtractor g,DeltaTracker delta) {
        var client=Minecraft.getInstance();
        if(!active(client) || client.gui.screen()!=null || world!=client.level) return;
        long now=System.nanoTime();prune(now);
        var camera=client.gameRenderer.mainCamera();
        Vec3 eye=camera.position();
        Matrix4f projection=camera.getViewRotationProjectionMatrix(new Matrix4f());
        for(var entry:chests.entrySet()) {
            BlockPos pos=entry.getKey();
            if(!client.level.getBlockState(pos).is(Blocks.CHEST)) continue;
            drawBox(g,eye,projection,pos);
            Point above=project(g,eye,projection,new Vec3(pos.getX()+.5,pos.getY()+1.22,pos.getZ()+.5));
            if(above!=null) {
                long seconds=Math.max(0,(CHEST_LIFETIME-(now-entry.getValue())+999_999_999L)/1_000_000_000L);
                String text=seconds+"s";
                int x=Math.round(above.x())-client.font.width(text)/2,y=Math.round(above.y())-9;
                g.text(client.font,text,x,y,0xff64ff79,true);
            }
        }
        BlockPos target=aimedChest(client);
        if(target==null) return;
        Vec3 sum=Vec3.ZERO;int count=0;
        for(Sample sample:samples) if(sample.chest().equals(target)) {sum=sum.add(sample.pos());count++;}
        if(count==0) return;
        Point marker=project(g,eye,projection,sum.scale(1.0/count));
        if(marker==null) return;
        int x=Math.round(marker.x()),y=Math.round(marker.y());
        int color=VisualFeatures.color(UnsClient.STATS.option("treasureChestColor",7,VisualFeatures.PALETTE.length));
        g.fill(x-5,y-5,x+6,y+6,0xdd080910);
        g.fill(x-4,y-4,x+5,y+5,0xff000000|(color&0xffffff));
        g.fill(x-2,y-2,x+3,y+3,0xff11131b);
        g.fill(x,y,x+1,y+1,0xffffffff);
    }
    private static Point project(GuiGraphicsExtractor g,Vec3 eye,Matrix4f projection,Vec3 pos) {
        var clip=new Vector4f((float)(pos.x-eye.x),(float)(pos.y-eye.y),(float)(pos.z-eye.z),1).mul(projection);
        if(clip.w<=.05f) return null;
        float nx=clip.x/clip.w,ny=clip.y/clip.w;
        if(Math.abs(nx)>2 || Math.abs(ny)>2) return null;
        return new Point((nx+1)*g.guiWidth()/2,(1-ny)*g.guiHeight()/2);
    }
    private static void drawBox(GuiGraphicsExtractor g,Vec3 eye,Matrix4f projection,BlockPos pos) {
        Point[] corners=new Point[8];
        for(int i=0;i<8;i++) {
            double x=pos.getX()+((i&1)==0?.05:.95);
            double y=pos.getY()+((i&2)==0?0:.9);
            double z=pos.getZ()+((i&4)==0?.05:.95);
            corners[i]=project(g,eye,projection,new Vec3(x,y,z));
        }
        for(int i=0;i<8;i++) for(int bit:new int[]{1,2,4})
            if((i&bit)==0 && corners[i]!=null && corners[i|bit]!=null)
                line(g,corners[i],corners[i|bit]);
    }
    private static void line(GuiGraphicsExtractor g,Point a,Point b) {
        float dx=b.x-a.x,dy=b.y-a.y;
        float length=(float)Math.hypot(dx,dy);
        if(length<=0 || length>2*Math.max(g.guiWidth(),g.guiHeight())) return;
        var pose=g.pose();pose.pushMatrix();pose.translate(a.x,a.y);pose.rotate((float)Math.atan2(dy,dx));
        g.fill(0,-1,Math.round(length),2,0xff48ff67);
        pose.popMatrix();
    }
}
