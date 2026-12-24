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
    private static final Map<BlockPos,Long> dismissed=new LinkedHashMap<>();
    private static Object world;
    private TreasureChestSolver() {}

    static void init() {
        tech.thatgravyboat.skyblockapi.api.SkyBlockAPI.getEventBus().register(new TreasureChestSolver());
        net.fabricmc.fabric.api.event.player.UseBlockCallback.EVENT.register((player,level,hand,hit)->{
            if(player==Minecraft.getInstance().player && active(Minecraft.getInstance())) dismiss(hit.getBlockPos());
            return net.minecraft.world.InteractionResult.PASS;
        });
        // Left-click dismissal is handled only by the physical mouse press.
        // AttackBlockCallback also fires when held mining moves onto a newly revealed chest.
    }
    public static void chestClicked() {
        var client=Minecraft.getInstance();
        if(!active(client) || client.gui.screen()!=null) return;
        BlockPos pos=aimedChest(client);
        if(pos!=null) dismiss(pos);
    }
    private static void dismiss(BlockPos pos) {
        if(!chests.containsKey(pos) && recent.stream().noneMatch(entry->entry.chest().equals(pos))) return;
        chests.remove(pos);
        recent.removeIf(entry->entry.chest().equals(pos));
        dismissed.put(pos.immutable(),System.nanoTime()+CHEST_LIFETIME);
    }
    private static boolean active(Minecraft client) {
        return UnsClient.STATS.flag("treasureChestSolver",false) && client.player!=null && client.level!=null
            && SkyblockContext.onSkyblock(client) && LocationAPI.INSTANCE.getIsland()==SkyBlockIsland.CRYSTAL_HOLLOWS;
    }
    /** One physical press replaces attack with vanilla use; held clicks do not repeat. */
    public static boolean remapChestClick() {
        var client=Minecraft.getInstance();
        if(!UnsClient.STATS.flag("treasureChestLeftClickOpen",false) || !active(client)
                || client.gui.screen()!=null || client.gui.overlay()!=null || aimedChest(client)==null) return false;
        ((dev.uns.client.mixin.MinecraftUseAccess)client).uns$useItem();
        return true;
    }
    private static BlockPos aimedChest(Minecraft client) {
        if(!(client.hitResult instanceof BlockHitResult hit) || client.level==null
                || !client.level.getBlockState(hit.getBlockPos()).is(Blocks.CHEST)) return null;
        return hit.getBlockPos();
    }
    private static void clear() {samples.clear();pending.clear();recent.clear();chests.clear();dismissed.clear();}
    private static void prune(long now) {
        while(!samples.isEmpty() && now-samples.peekFirst().time()>PARTICLE_LIFETIME) samples.removeFirst();
        while(!pending.isEmpty() && now-pending.peekFirst().time()>MATCH_WINDOW) pending.removeFirst();
        while(!recent.isEmpty() && now-recent.peekFirst().time()>MATCH_WINDOW) recent.removeFirst();
        chests.entrySet().removeIf(e->now-e.getValue()>=CHEST_LIFETIME);
        dismissed.entrySet().removeIf(e->now>=e.getValue());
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
            if(candidate.chest().distToCenterSqr(client.player.position())<=100 && !chests.containsKey(candidate.chest()) && !dismissed.containsKey(candidate.chest())) {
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
            dismissed.remove(pos);
            chests.remove(pos);
            samples.removeIf(sample->sample.chest().equals(pos));
            recent.removeIf(entry->entry.chest().equals(pos));
            return;
        }
        if(pos.distToCenterSqr(client.player.position())>100 || chests.containsKey(pos) || dismissed.containsKey(pos)) return;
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
        var current=Minecraft.getInstance();
        if(active(current) && packet.getSound().value().location().equals(SoundEvents.CHEST_OPEN.location())) {
            BlockPos opened=aimedChest(current);
            if(opened!=null && new Vec3(packet.getX(),packet.getY(),packet.getZ()).closerThan(Vec3.atCenterOf(opened),2)) dismiss(opened);
        }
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
        int chestColor=VisualFeatures.color(UnsClient.STATS.option("treasureChestHighlightColor",0,VisualFeatures.PALETTE.length));
        for(var entry:chests.entrySet()) {
            BlockPos pos=entry.getKey();
            if(!client.level.getBlockState(pos).is(Blocks.CHEST)) continue;
            drawBox(g,eye,projection,pos,chestColor);
            Point center=tracerTarget(g,eye,projection,Vec3.atCenterOf(pos));
            if(center!=null && UnsClient.STATS.flag("treasureChestTracers",true))
                line(g,new Point(g.guiWidth()/2f,g.guiHeight()/2f),center,0xb0000000|(chestColor&0xffffff),1);
            if(UnsClient.STATS.flag("treasureChestDistance",true)) {
                Point below=project(g,eye,projection,new Vec3(pos.getX()+.5,pos.getY()-.15,pos.getZ()+.5));
                if(below!=null) {
                    String distance=Math.round(client.player.position().distanceTo(Vec3.atCenterOf(pos)))+"m";
                    g.text(client.font,distance,Math.round(below.x())-client.font.width(distance)/2,
                        Math.round(below.y())+3,chestColor,true);
                }
            }
            Point above=project(g,eye,projection,new Vec3(pos.getX()+.5,pos.getY()+1.22,pos.getZ()+.5));
            if(above!=null) {
                long seconds=Math.max(0,(CHEST_LIFETIME-(now-entry.getValue())+999_999_999L)/1_000_000_000L);
                String text=seconds+"s";
                int x=Math.round(above.x())-client.font.width(text)/2,y=Math.round(above.y())-9;
                g.text(client.font,text,x,y,chestColor,true);
            }
        }
        BlockPos target=aimedChest(client);
        if(target==null) return;
        Sample latest=null;
        for(Sample sample:samples) if(sample.chest().equals(target)) latest=sample;
        if(latest==null) return;
        Point marker=project(g,eye,projection,latest.pos());
        if(marker==null) return;
        int x=Math.round(marker.x()),y=Math.round(marker.y());
        int color=VisualFeatures.color(UnsClient.STATS.option("treasureChestColor",7,VisualFeatures.PALETTE.length));
        // Hollow target ring keeps the actual lock particle visible in the center.
        for(int i=0;i<32;i++) {
            double a=i*Math.PI/16,b=(i+1)*Math.PI/16;
            Point from=new Point(x+7*(float)Math.cos(a),y+7*(float)Math.sin(a));
            Point to=new Point(x+7*(float)Math.cos(b),y+7*(float)Math.sin(b));
            line(g,from,to,0xee080910,3);
            line(g,from,to,color,1);
        }
    }
    private static Point project(GuiGraphicsExtractor g,Vec3 eye,Matrix4f projection,Vec3 pos) {
        var clip=new Vector4f((float)(pos.x-eye.x),(float)(pos.y-eye.y),(float)(pos.z-eye.z),1).mul(projection);
        if(clip.w<=.05f) return null;
        float nx=clip.x/clip.w,ny=clip.y/clip.w;
        if(Math.abs(nx)>2 || Math.abs(ny)>2) return null;
        return new Point((nx+1)*g.guiWidth()/2,(1-ny)*g.guiHeight()/2);
    }
    /** Keep tracer endpoints on screen, including targets behind the camera. */
    private static Point tracerTarget(GuiGraphicsExtractor g,Vec3 eye,Matrix4f projection,Vec3 pos) {
        var clip=new Vector4f((float)(pos.x-eye.x),(float)(pos.y-eye.y),(float)(pos.z-eye.z),1).mul(projection);
        if(!Float.isFinite(clip.x) || !Float.isFinite(clip.y) || !Float.isFinite(clip.w)) return null;
        float cx=g.guiWidth()/2f,cy=g.guiHeight()/2f;
        float denominator=Math.max(.001f,Math.abs(clip.w));
        float dx=clip.x/denominator*cx,dy=-clip.y/denominator*cy;
        if(clip.w<=.05f && Math.abs(dx)+Math.abs(dy)<.001f) dy=cy;
        float limitX=Math.max(1,cx-5),limitY=Math.max(1,cy-5);
        float fit=Math.max(Math.abs(dx)/limitX,Math.abs(dy)/limitY);
        if(clip.w<=.05f) {
            if(fit>0) {dx/=fit;dy/=fit;}
        } else if(fit>1) {dx/=fit;dy/=fit;}
        return new Point(cx+dx,cy+dy);
    }
    private static void drawBox(GuiGraphicsExtractor g,Vec3 eye,Matrix4f projection,BlockPos pos,int color) {
        Point[] corners=new Point[8];
        for(int i=0;i<8;i++) {
            double x=pos.getX()+((i&1)==0?.05:.95);
            double y=pos.getY()+((i&2)==0?0:.9);
            double z=pos.getZ()+((i&4)==0?.05:.95);
            corners[i]=project(g,eye,projection,new Vec3(x,y,z));
        }
        for(int i=0;i<8;i++) for(int bit:new int[]{1,2,4})
            if((i&bit)==0 && corners[i]!=null && corners[i|bit]!=null)
                line(g,corners[i],corners[i|bit],0xdd000000|(color&0xffffff),1);
    }
    private static void line(GuiGraphicsExtractor g,Point a,Point b,int color,int thickness) {
        float dx=b.x-a.x,dy=b.y-a.y;
        float length=(float)Math.hypot(dx,dy);
        if(length<=0 || length>2*Math.max(g.guiWidth(),g.guiHeight())) return;
        var pose=g.pose();pose.pushMatrix();pose.translate(a.x,a.y);pose.rotate((float)Math.atan2(dy,dx));
        g.fill(0,-thickness/2,Math.max(1,Math.round(length)),(thickness+1)/2,color);
        pose.popMatrix();
    }
}
