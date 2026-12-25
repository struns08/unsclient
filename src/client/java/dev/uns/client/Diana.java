package dev.uns.client;

import java.util.*;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.event.player.AttackBlockCallback;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import tech.thatgravyboat.skyblockapi.api.data.MayorPerks;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelExtractionEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundLevelParticlesPacket;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import tech.thatgravyboat.skyblockapi.api.location.LocationAPI;
import tech.thatgravyboat.skyblockapi.api.location.SkyBlockIsland;
import tech.thatgravyboat.skyblockapi.api.profile.PetsAPI;

/** Mythological Ritual in the Hub. Only an explicit key press can initiate a warp. */
public final class Diana {
    static final String DEFAULT_SOUND="entity.experience_orb.pickup";
    private static final DianaBurrows burrows=new DianaBurrows();
    private record Waypoint(DianaRules.Shared info,BlockPos pos,long expires) {}
    private static final Map<String,Waypoint> shared=new LinkedHashMap<>();
    private static final Set<Entity> rares=new HashSet<>();
    private static final Set<String> locked=new HashSet<>();
    private static ClientLevel world;
    private static boolean active,holding,hasSpade,sent,ritual;
    private static long lastWarn,lastDig,lastShare,lastWarp,lastClick,until,confirmedUntil;
    private static BlockPos clicked,target;
    private static String pending;
    private static Entity own;
    private static DianaRules.Warp warp,requested;
    private static int ticks;
    private Diana() {}

    static void init() {
        net.fabricmc.fabric.api.client.screen.v1.ScreenEvents.AFTER_INIT.register((mc,screen,w,h)->{
            if(screen instanceof net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?>)
                net.fabricmc.fabric.api.client.screen.v1.ScreenEvents.afterForeground(screen).register((s,g,mx,my,dt)->{
                    if(active) DianaTracker.drawHud(g,null);
                });
        });
        UseItemCallback.EVENT.register(Diana::use);
        UseBlockCallback.EVENT.register((player,level,hand,hit)->use(player,level,hand));
        AttackBlockCallback.EVENT.register((player,level,hand,pos,face)->{
            if(active && level==world && hand==InteractionHand.MAIN_HAND && spade(player.getMainHandItem())) {
                clicked=pos.immutable();lastClick=System.currentTimeMillis();
            }
            return InteractionResult.PASS;
        });
        LevelExtractionEvents.END_EXTRACTION.register(context->drawWorld());
        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("uns","diana"),(g,d)->{
            if(active && Minecraft.getInstance().gui.screen()==null) DianaTracker.drawHud(g,warp);
        });
    }
    private static InteractionResult use(Player player,Level level,InteractionHand hand) {
        if(level==world && hand==InteractionHand.MAIN_HAND && enabled() && !player.isSpectator()
            && LocationAPI.INSTANCE.getIsland()==SkyBlockIsland.HUB && spade(player.getMainHandItem())) {
            long now=System.currentTimeMillis();
            confirmedUntil=now+120_000;
            if(flag("guess",false)) burrows.useSpade(now);
        }
        return InteractionResult.PASS;
    }
    static boolean enabled() {return UnsClient.STATS.flag("diana",false);}
    static boolean flag(String key,boolean fallback) {return UnsClient.STATS.flag("diana."+key,fallback);}
    static int option(String key,int fallback,int count) {return UnsClient.STATS.option("diana."+key,fallback,count);}
    static int color(String key,int fallback) {return VisualFeatures.color(option(key,fallback,VisualFeatures.PALETTE.length));}
    static void title(String text) {
        var hud=Minecraft.getInstance().gui.hud;
        hud.setTimes(1,34,5);
        hud.setTitle(Component.literal(text).withColor(0xffff55));
    }
    static String itemId(ItemStack stack) {
        if(stack.isEmpty()) return "";
        String id=tech.thatgravyboat.skyblockapi.utils.extentions.ItemStackExtensionsKt.getSkyBlockId(stack);
        if(id!=null && !id.isBlank()) return id;
        // Item custom data can arrive before the API has populated its item cache.
        var data=stack.get(net.minecraft.core.component.DataComponents.CUSTOM_DATA);
        if(data==null) return "";
        var tag=data.copyTag();
        return tag.getStringOr("id",tag.getCompoundOrEmpty("ExtraAttributes").getStringOr("id",""));
    }
    private static boolean spade(ItemStack stack) {
        return switch(itemId(stack)) {
            case "ANCESTRAL_SPADE","ARCHAIC_SPADE","DEIFIC_SPADE" -> true;
            default -> false;
        };
    }
    static void clearShared() {shared.clear();own=null;pending=null;sent=false;}
    static void reset(boolean all) {
        burrows.reset(all || flag("clear",false));
        clearShared();rares.clear();
        active=holding=hasSpade=ritual=false;
        target=clicked=null;warp=requested=null;until=lastDig=lastClick=0;
        ticks=0;
        if(all) {locked.clear();confirmedUntil=0;world=null;}
        DianaTracker.leave();
    }
    static void tick(Minecraft mc) {
        boolean doWarp=false,doShare=false;
        while(UnsClient.dianaWarpKey.consumeClick()) doWarp=true;
        while(UnsClient.dianaShareKey.consumeClick()) doShare=true;
        if(!enabled() || mc.player==null || mc.level==null) {
            if(world!=null) reset(true);
            return;
        }
        if(mc.level!=world) {reset(false);world=mc.level;}
        if(!SkyblockContext.onSkyblock(mc) || LocationAPI.INSTANCE.getIsland()!=SkyBlockIsland.HUB) {
            if(active) reset(false);
            return;
        }
        long now=System.currentTimeMillis();
        if(ticks++%10==0) {
            var perks=MayorPerks.INSTANCE;
            ritual=perks.getMYTHOLOGICAL_RITUAL().getActive() || perks.getPERKPOCALYPSE().getActive();
            hasSpade=false;
            for(int i=0;i<9;i++) if(spade(mc.player.getInventory().getItem(i))) {hasSpade=true;break;}
        }
        active=hasSpade && now>=until && (ritual || now<confirmedUntil);
        if(!active) {DianaTracker.leave();return;}
        holding=spade(mc.player.getMainHandItem());
        boolean free=mc.gui.screen()==null;
        if(holding && flag("pet",true) && now-lastWarn>30_000 && ticks>40
                && !Objects.toString(PetsAPI.INSTANCE.getPet(),"").toLowerCase(Locale.ROOT).contains("griffin")) {
            lastWarn=now;
            title("Griffin Pet!");
        }
        burrows.tick(now,holding);
        if(!flag("sharing",false)) clearShared();
        shared.values().removeIf(w->w.expires<=now);
        if(ticks%4==0) updateMobs(mc,now);
        if(doShare && free) share(now);
        chooseTarget(mc.player.position(),now);
        if(doWarp && free && warp!=null && mc.getConnection()!=null && now-lastWarp>1000) {
            requested=warp;lastWarp=now;
            mc.getConnection().sendCommand("warp "+warp.command());
        }
        DianaTracker.tick(mc,now);
    }
    private static void chooseTarget(Vec3 from,long now) {
        target=null;warp=null;
        double closest=Double.MAX_VALUE;
        if(!focus()) for(var e:burrows.markers.entrySet()) {
            if(!visible(e.getValue())) continue;
            double d=from.distanceToSqr(Vec3.atCenterOf(e.getKey()));
            if(d<closest) {closest=d;target=e.getKey();}
        }
        for(var mark:shared.values()) {
            double d=from.distanceToSqr(Vec3.atCenterOf(mark.pos));
            if(d<closest) {closest=d;target=mark.pos;}
        }
        if(target==null || !flag("warp",false) || burrows.fitting(now) || own!=null && own.isAlive()) return;
        var p=Vec3.atCenterOf(target);
        warp=DianaRules.nearest(p.x,p.y,p.z,Math.sqrt(closest),option("difference",10,201),
            id->locked.contains(id) || flag("ignore."+id,id.equals("taylor")));
    }
    private static boolean focus() {return !shared.isEmpty() && flag("focus",false);}
    private static boolean visible(DianaBurrows.Mark m) {
        return m.kind()==DianaBurrows.Kind.GUESS?flag("guess",false):flag("nearby",false);
    }
    public static void particle(ClientboundLevelParticlesPacket packet) {
        if(active && (flag("guess",false) || flag("nearby",false))) burrows.particle(packet,System.currentTimeMillis());
    }
    public static boolean mute(ClientboundSoundPacket p) {
        return active && flag("mute",true) && p.getSound().value().location().getPath().startsWith("music")
            && !(p.getPitch()==1 && p.getVolume()==1 && p.getX()==0 && p.getY()==0 && p.getZ()==0);
    }
    static boolean chat(String raw) {
        if(!active && (!hasSpade || LocationAPI.INSTANCE.getIsland()!=SkyBlockIsland.HUB)) return true;
        String s=raw.replaceAll("§.","").strip();
        long now=System.currentTimeMillis();
        if(s.equals("The mythological ritual isn't active!")) {
            until=now+30_000;confirmedUntil=0;active=false;return true;
        }
        var chain=DianaRules.CHAIN.matcher(s);
        if(chain.matches() || DianaRules.SPAWN.matcher(s).matches() || DianaRules.COINS.matcher(s).matches()) {
            confirmedUntil=now+120_000;until=0;active=true;
        }
        if(!active) return true;
        if(requested!=null && now-lastWarp<4000 && (s.contains("haven't unlocked") || s.contains("not unlocked")
                || s.contains("not yet unlocked"))) {locked.add(requested.command());requested=null;}
        if(chain.matches()) {
            boolean end=chain.group(1).equals(chain.group(2));
            Vec3 player=Minecraft.getInstance().player.position();
            var nearest=burrows.markers.keySet().stream().filter(p->player.closerThan(Vec3.atCenterOf(p),6))
                .min(Comparator.comparingDouble(p->Vec3.atCenterOf(p).distanceToSqr(player))).orElse(null);
            burrows.dug(now-lastClick<1500?clicked:nearest,end,now);
            if(end && flag("guess",false) && flag("warnChain",true)
                && burrows.markers.keySet().stream().noneMatch(p->player.closerThan(Vec3.atCenterOf(p),90))) title("Use Spade");
            DianaTracker.burrow();
        }
        var spawn=DianaRules.SPAWN.matcher(s);
        if(spawn.matches() && DianaRules.MOBS.contains(spawn.group(1))) {
            String name=spawn.group(1);
            if(DianaRules.RARE.contains(name) && flag("sharing",false)) {
                pending=name;lastDig=now;own=null;sent=false;
            }
            if(flag("mobs",false)) {
                DianaTracker.mob(name);
                if(flag("blackHole",false) && Set.of("Cretan Bull","Harpy","Minotaur").contains(name)) title("Black Hole");
                return !flag("hideChat",false);
            }
        }
        var coins=DianaRules.COINS.matcher(s);
        if(coins.matches()) {
            try {DianaTracker.coins(Long.parseLong(coins.group(1).replace(",","")));}
            catch(NumberFormatException ignored) {}
        }
        if(!flag("sharing",false)) return true;
        var msg=DianaRules.shared(s,flag("global",false));
        if(msg==null || msg.player().equalsIgnoreCase(Minecraft.getInstance().player.getGameProfile().name())) return true;
        if(msg.dead()) {shared.remove(msg.player());return true;}
        if(!flag("receive."+msg.mob(),true)) return true;
        var p=BlockPos.containing(msg.x(),msg.y(),msg.z());
        var previous=shared.put(msg.player(),new Waypoint(msg,p,now+75_000));
        if(previous==null || !previous.pos.equals(p)) {
            title(msg.mob()+" · "+msg.player());
            playSound();
        }
        return true;
    }
    static void playSound() {
        var id=Identifier.tryParse(UnsClient.STATS.textOption("diana.sound",DEFAULT_SOUND).strip());
        var sound=id==null?null:BuiltInRegistries.SOUND_EVENT.getValue(id);
        if(sound==null) {title("Unknown sound");return;}
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(sound,.5f+option("pitch",5,16)*.1f,1f));
    }
    static int highlight(Entity e) {
        return active && rares.contains(e) && flag("highlight",true)?color("highlightColor",4):0;
    }
    private static void updateMobs(Minecraft mc,long now) {
        rares.clear();
        if(!flag("highlight",true) && !flag("sharing",false)) return;
        double best=12*12;
        for(var entity:world.entitiesForRendering()) {
            if(entity==mc.player || !entity.isAlive() || !(entity instanceof net.minecraft.client.player.RemotePlayer)) continue;
            String name=entity.getName().getString().replaceAll("§.","").strip();
            if(!DianaRules.RARE.contains(name)) continue;
            rares.add(entity);
            double distance=entity.distanceToSqr(mc.player);
            if(name.equals(pending) && now-lastDig<=1500 && distance<best) {own=entity;best=distance;}
        }
        if(own!=null && pending!=null) {
            pending=null;
            if(flag("instant",true)) share(now);
            else if(flag("share."+own.getName().getString().strip(),true))
                title("Share · "+UnsClient.dianaShareKey.getTranslatedKeyMessage().getString());
        }
        if(own!=null && (!own.isAlive() || now-lastDig>75_000)) {
            if(sent && own instanceof net.minecraft.world.entity.LivingEntity mob && mob.isDeadOrDying()
                    && flag("sharing",false) && mc.getConnection()!=null) mc.getConnection().sendCommand("pc Rare Diana Mob dead!");
            own=null;sent=false;
        }
    }
    private static void share(long now) {
        if(!flag("sharing",false) || own==null || !own.isAlive() || now-lastShare<5000) return;
        String name=own.getName().getString().replaceAll("§.","").strip();
        var connection=Minecraft.getInstance().getConnection();
        if(connection==null || !DianaRules.RARE.contains(name) || !flag("share."+name,true)) return;
        var p=own.blockPosition();
        connection.sendCommand("pc x: "+p.getX()+", y: "+p.getY()+", z: "+p.getZ()+" | "+name);
        lastShare=now;sent=true;
    }

    private static void drawWorld() {
        var mc=Minecraft.getInstance();
        if(!active || mc.player==null || mc.gui.hud.isHidden()) return;
        if(!focus()) for(var e:burrows.markers.entrySet()) {
            var mark=e.getValue();
            if(!visible(mark)) continue;
            draw(e.getKey(),mark.kind().label,mark.kind().color());
            if(flag("sub",false)) {
                var prev=Vec3.atCenterOf(e.getKey());
                for(var p:mark.alternatives()) {
                    Gizmos.cuboid(new AABB(p),GizmoStyle.stroke(0x99999999)).setAlwaysOnTop();
                    Gizmos.line(prev,Vec3.atCenterOf(p),0x99999999).setAlwaysOnTop();
                    prev=Vec3.atCenterOf(p);
                }
            }
        }
        for(var waypoint:shared.values()) {
            long seconds=Math.max(0,(waypoint.expires-System.currentTimeMillis()+999)/1000);
            draw(waypoint.pos,waypoint.info.mob()+" · "+waypoint.info.player()+(flag("despawn",true)?" "+seconds+"s":""),color("highlightColor",4));
        }
    }
    private static void draw(BlockPos p,String label,int tint) {
        var mc=Minecraft.getInstance();
        var center=Vec3.atCenterOf(p);
        double distance=center.distanceTo(mc.player.position());
        var style=option("block",0,2)==0?GizmoStyle.fill(tint & 0xffffff | 0x65000000)
            :GizmoStyle.stroke(tint,option("outline",0,10)+1f);
        Gizmos.cuboid(new AABB(p),style).setAlwaysOnTop();
        int beacon=option("beacon",11,402)-1;
        if(beacon>=0 && distance>=beacon) Gizmos.line(center,center.add(0,150,0),tint & 0xffffff | 0x88000000,4).setAlwaysOnTop();
        if(p.equals(target) && flag("line",true)) {
            var camera=mc.gameRenderer.mainCamera();
            Gizmos.line(camera.position().add(new Vec3(camera.forwardVector())),center,tint,2).setAlwaysOnTop();
        }
        float scale=(10+option("scale",90,241))/100f;
        Gizmos.billboardTextOverBlock(label+" "+Math.round(distance)+"m",p,0,tint,scale*(float)Math.max(1,distance/14)).setAlwaysOnTop();
    }
}
