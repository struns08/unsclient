package dev.uns.client;

import java.util.*;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelExtractionEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.gizmos.*;
import net.minecraft.network.protocol.game.ClientboundLevelParticlesPacket;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.phys.Vec3;
import tech.thatgravyboat.skyblockapi.api.location.LocationAPI;

/** Observed hotspot labels plus ring particles; native horizontal disk renderer.
 * SkyOcean HotspotAPI was a behavioral reference for the particle protocol. */
public final class FishingHotspots {
    static final int MODULE=98;
    static final int DEFAULT_OPACITY=75; // Stored as 0..75, displayed as 5..80 percent.
    private static final class Spot {
        Vec3 center;final Set<Integer> entities=new HashSet<>();final HotspotRules.Samples samples=new HotspotRules.Samples();int color=0xff69b4;
        Spot(Vec3 center) {this.center=center;}
    }
    private static final List<Spot> spots=new ArrayList<>();
    private static Object world;
    private static int ticks;
    static boolean enabled() {return UnsClient.STATS.flag("fishingHelpers",false);}
    static void init() {
        tech.thatgravyboat.skyblockapi.api.SkyBlockAPI.getEventBus().register(new FishingHotspots());
        ClientTickEvents.END_CLIENT_TICK.register(mc->{
            if(world!=mc.level || !enabled()) {clear();world=mc.level;}
            if(mc.level==null || mc.player==null || !enabled() || !SkyblockContext.onSkyblock(mc) || ticks++%20!=0) return;
            spots.removeIf(spot->spot.entities.stream().noneMatch(id->{var e=mc.level.getEntity(id);return e!=null && !e.isRemoved();}));
            for(Entity entity:mc.level.entitiesForRendering()) {
                if(!(entity instanceof ArmorStand) && !(entity instanceof Display.TextDisplay)) continue;
                var name=entity instanceof Display.TextDisplay display?display.getText():entity.getCustomName();
                if(name!=null && HotspotRules.label(name.getString())) observe(entity);
            }
        });
        LevelExtractionEvents.END_EXTRACTION.register(context->render());
    }
    @tech.thatgravyboat.skyblockapi.api.events.base.Subscription
    private void named(tech.thatgravyboat.skyblockapi.api.events.entity.NameChangedEvent event) {
        if(enabled() && HotspotRules.label(event.getLiteralComponent())) observe(event.getInfoLineEntity());
    }
    private static void observe(Entity entity) {
        var mc=Minecraft.getInstance();if(mc.level==null || mc.player==null || entity.level()!=mc.level || !SkyblockContext.onSkyblock(mc) || entity.distanceToSqr(mc.player)>128*128) return;
        if(world!=mc.level) {clear();world=mc.level;}
        BlockPos start=entity.blockPosition();Vec3 center=null;
        for(int i=0;i<=4;i++) {BlockPos pos=start.below(i);var fluid=mc.level.getFluidState(pos);
            if(!fluid.isEmpty()) {center=new Vec3(entity.getX(),pos.getY()+fluid.getHeight(mc.level,pos)+.03,entity.getZ());break;}}
        if(center==null) return;
        for(Spot spot:spots) if(spot.center.distanceToSqr(center)<.5) {spot.entities.add(entity.getId());spot.center=center;return;}
        if(spots.size()>=64) return;
        Spot spot=new Spot(center);spot.entities.add(entity.getId());spots.add(spot);
    }
    public static void particle(ClientboundLevelParticlesPacket packet) {
        var mc=Minecraft.getInstance();if(!enabled() || mc.level==null || world!=mc.level || spots.isEmpty() || !SkyblockContext.onSkyblock(mc)) return;
        var island=LocationAPI.INSTANCE.getIsland();String location=island==null?"":island.name();
        int color;
        if(packet.particle() instanceof DustParticleOptions dust && packet.count()==0 && packet.xDist()==1f && packet.xMaxSpeed()==1f) {
            var rgb=dust.getColor();color=HotspotRules.color(rgb.x,rgb.y,rgb.z);
        } else if(location.equals("CRIMSON_ISLE") && packet.particle().getType()==ParticleTypes.SMOKE && (packet.count()==2 || packet.count()==5)) color=0x666666;
        else return;
        float maximum=HotspotRules.maxRadius(location);Spot nearest=null;double best=Double.MAX_VALUE;
        for(Spot spot:spots) {
            double distance=Math.hypot(packet.x()-spot.center.x,packet.z()-spot.center.z);
            if(Math.abs(packet.y()-spot.center.y)<2 && distance<=maximum+.1 && distance<best) {nearest=spot;best=distance;}
        }
        if(nearest!=null) {nearest.samples.add(best,maximum);nearest.color=color;}
    }
    static void clear() {spots.clear();}
    private static void render() {
        var mc=Minecraft.getInstance();if(!enabled() || mc.player==null || mc.level!=world || mc.gui.screen()!=null || mc.gui.hud.isHidden()) return;
        int alpha=Math.round((5+UnsClient.STATS.option("fishingHotspotOpacity",DEFAULT_OPACITY,76))*2.55f);
        for(Spot spot:spots) {
            float radius=spot.samples.radius();if(radius<=0 || mc.player.distanceToSqr(spot.center)>128*128) continue;
            if(UnsClient.STATS.flag("fishingHotspotFill",true)) Gizmos.circle(spot.center,radius,GizmoStyle.fill((spot.color&0xffffff)|alpha<<24));
            if(UnsClient.STATS.flag("fishingHotspotOutline",true)) Gizmos.circle(spot.center,radius,GizmoStyle.stroke((spot.color&0xffffff)|0xcc000000,1.5f));
        }
    }
    private FishingHotspots() {}
}
