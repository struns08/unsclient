package dev.uns.client.dungeon;

import static dev.uns.client.DungeonTools.*;
import static dev.uns.client.dungeon.DungeonManager.*;

import java.util.*;
import com.google.gson.JsonObject;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Guardian;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

final class DungeonMobs {
    static final Map<Entity,Integer> radar=new IdentityHashMap<>();
    private static final Map<Entity,Integer> outlines=new IdentityHashMap<>(),boxes=new IdentityHashMap<>();
    private static final Set<Entity> hidden=new HashSet<>(),tracers=new HashSet<>();
    private static final Set<String> rare=new HashSet<>();
    static final Set<String> guardians=new TreeSet<>();
    private static final JsonObject LIVIDS=RoomIndex.json("livid.json",JsonObject.class).getAsJsonObject("livids");
    private static final Map<String,String> skulls=new HashMap<>();
    static {
        var textures=RoomIndex.json("skulls.json",JsonObject.class);
        textures.entrySet().forEach(e->skulls.put(e.getValue().getAsString(),e.getKey()));
    }
    private static int lividId,lividColor;
    private static String real="";
    static int glow(Entity e) {return outlines.getOrDefault(e,0);}
    static boolean hidden(Entity e) {return hidden.contains(e);}
    static void reset() {
        radar.clear();outlines.clear();boxes.clear();hidden.clear();tracers.clear();guardians.clear();rare.clear();
        lividId=0;real="";
    }
    static int classColor(String name) {
        for(var p:API.getTeammates()) if(name.equals(p.getName())) return classTint(String.valueOf(p.getDungeonClass()));
        return 0xffdddddd;
    }
    static int classTint(String name) {
        return switch(name.toUpperCase(Locale.ROOT)) {
            case "ARCHER" -> 0xffffbc48;
            case "BERSERK","BERSERKER" -> 0xffff5050;
            case "HEALER" -> 0xffff88dc;
            case "MAGE" -> 0xff54ebff;
            case "TANK" -> 0xff50df75;
            default -> 0xffdddddd;
        };
    }
    static String texture(ItemStack item) {
        var profile=item.get(DataComponents.PROFILE);
        if(profile==null) return "";
        for(var p:profile.partialProfile().properties().get("textures")) return p.value();
        return "";
    }
    private static void livid(Minecraft mc) {
        if(DungeonRun.now()-DungeonRun.bossAt<2000) return;
        var b=mc.level.getBlockState(new BlockPos(5,110,42)).getBlock();
        var wool=Blocks.WOOL;
        String key=b==wool.red()?"§cRed":b==wool.yellow()?"§eYellow":b==wool.lime()?"§aGreen":
            b==wool.green()?"§2Dark Green":b==wool.blue()?"§9Blue":b==wool.magenta()?"§dLight Purple":
            b==wool.purple()?"§5Dark Purple":b==wool.gray()?"§7Gray":b==wool.white()?"§fWhite":"";
        if(key.isEmpty()) return;
        String name=LIVIDS.getAsJsonObject(key).get("name").getAsString()+" Livid";
        if(!name.equals(real)) {
            real=name;
            String message=text("lividText","[color] · [name]").replace("[name]",name).replace("[color]",key.substring(2));
            if(on("livid.enableLividColorText")) DungeonRun.local(message);
            if(on("livid.enableLividColorTitle")) title(message);
        }
        lividColor=on("livid.solid")?color("lividColor",2):0xff000000|net.minecraft.network.chat.Style.EMPTY.applyFormat(net.minecraft.ChatFormatting.getByCode(key.charAt(1))).getColor().getValue();
        if(lividId!=0 && mc.level.getEntity(lividId)!=null) return;
        lividId=0;
        for(var p:mc.level.players()) if(p.getGameProfile().name().equals(real)) {lividId=p.getId();break;}
    }
    static void update(Minecraft mc) {
        radar.clear();outlines.clear();boxes.clear();hidden.clear();tracers.clear();guardians.clear();
        boolean f5=floor.endsWith("5") && isInBoss();
        if(f5 && group(70)) livid(mc);
        boolean clean=on("cleanEnd") && DungeonRun.finished;
        boolean damage=isInBoss() && (on("damageSplashBoss") || DungeonRun.terracotta && on("terracotta.hideDamageSplash"));
        var mates=new HashSet<String>();
        for(var p:API.getTeammates()) mates.add(p.getName());
        for(var e:mc.level.entitiesForRendering()) {
            if(e==mc.player) continue;
            if(e instanceof Player player && mates.contains(player.getGameProfile().name())) {
                if(on("classBasedPlayerGlow") && !(f5 && on("hideGlowLivid"))) outlines.put(e,classColor(player.getGameProfile().name()));
                continue;
            }
            if(clean && e instanceof LivingEntity && !(on("cleanGuardians") && e instanceof Guardian)) {hidden.add(e);continue;}
            if(e instanceof Zombie z && z.isBaby() && z.isDeadOrDying() && (floor.endsWith("6") || floor.endsWith("7"))
                && !z.hasItemInSlot(EquipmentSlot.HEAD) && !z.hasItemInSlot(EquipmentSlot.CHEST)
                && !z.hasItemInSlot(EquipmentSlot.LEGS) && !z.hasItemInSlot(EquipmentSlot.FEET)) DungeonRun.bonus("Mimic",true);
            if(!(e instanceof ArmorStand || e instanceof Player || e instanceof ItemEntity)) continue;
            String name=clean(e instanceof ItemEntity item?item.getItem().getHoverName().getString():e.getName().getString());
            for(String npc:List.of("Trinity","Tomioka","Duncan")) if(!rare.contains(npc) && (name.equals(npc) || name.equals("[NPC] "+npc))) {
                rare.add(npc);
                if(on("rareRoomAlert.enabled") && on("rareRoomAlert.showFor"+npc)) alert(npc+" found!");
                if(npc.equals("Trinity") && on("trinityParty")) party("Trinity at "+e.getBlockX()+", "+e.getBlockY()+", "+e.getBlockZ());
            }
            if(e instanceof Player && name.equals("Shadow Assassin") && !isInBoss()) {
                int color=color("starColor",1);
                if(on("radar")) radar.put(e,on("minibossColors")?0xffbb77ef:color("radarColor",1));
                if(on("starredMobBoundingBoxes")) boxes.put(e,color("boxColor",1));
                if(on("starredMobGlow")) outlines.put(e,color);
            }
            if(f5 && lividId!=0 && (e.getId()==lividId || name.endsWith(" Livid"))) {
                if(e.getId()==lividId) {
                    if(on("livid.enableLividColorGlow")) outlines.put(e,lividColor);
                    if(on("livid.enableLividColorBoundingBox")) boxes.put(e,lividColor);
                } else if(on("livid.hideWrong") && e instanceof Player) hidden.add(e);
            }
            if(on("highlightDoorKeys") && (name.equals("Blood Key") || name.equals("Wither Key"))) {
                boxes.put(e,0xffffc844);outlines.put(e,0xffffc844);
            }
            if(hideDrop(name)) hidden.add(e);
            if(!(e instanceof ArmorStand stand)) continue;
            if(damage && name.matches("[✧✯✷✹✴✶✦⚔]?[\\d,.]+[kKmMbB]?[✧✯✷✹✴✶✦⚔]?")) hidden.add(e);
            if(floor.endsWith("3") && isInBoss() && on("theProfessor.floor3GuardianHealthDisplay") &&
                (name.contains(" Guardian ") || name.contains("The Professor ")) && name.contains("❤")) guardians.add(name);
            if(!group(69) && !on("radar") && !on("starredMobBoundingBoxes")) continue;
            var head=stand.getItemBySlot(EquipmentSlot.HEAD);
            if(!head.isEmpty()) {
                if(head.is(Items.SKELETON_SKULL)) {
                    if(on("hideSkeletonSkull")) hidden.add(e);
                    else if(on("highlightSkeletonSkull")) boxes.put(e,0xfff9bc40);
                }
                if(hideDrop(clean(head.getHoverName().getString())) || hideSkull(head)) hidden.add(e);
            }
            if(on("hideHealerFairy") && "HEALER_FAIRY".equals(skulls.get(texture(stand.getMainHandItem())))) hidden.add(e);
            if(on("hideHealerOrbs") && (name.startsWith("DAMAGE ") || name.startsWith("ABILITY DAMAGE ") || name.startsWith("DEFENSE "))) hidden.add(e);
            boolean fel=name.contains("Fel ") && on("fel"),mite=name.contains("Deathmite") && on("highlightDeathmites");
            int mini=name.contains("Shadow Assassin")?0xffbb77ef:name.contains("Lost Adventurer")?0xffffb639:
                name.contains("Angry Archaeologist")?0xff65dcff:name.contains("King Midas")?0xffffec54:0;
            boolean star=(name.contains("✯") || name.contains("✪") || mini!=0) && (on("starredMobGlow") || on("starredMobBoundingBoxes") || on("radar"));
            if(!fel && !mite && !star) continue;
            var target=mc.level.getEntitiesOfClass(LivingEntity.class,stand.getBoundingBox().inflate(.55,.35,.55).expandTowards(0,-3,0),
                mob->!(mob instanceof ArmorStand) && mob!=mc.player && !(mob instanceof Player p && mates.contains(p.getGameProfile().name())))
                .stream().min(Comparator.comparingDouble(m->m.position().add(0,m.getBbHeight(),0).distanceToSqr(stand.position()))).orElse(null);
            Entity marked=target==null?stand:target;
            int c=fel?color("felColor",8):mite?0xffff3333:color("starColor",1);
            if(star && on("radar")) radar.put(marked,mini!=0 && on("minibossColors")?mini:color("radarColor",1));
            if(fel || mite) boxes.put(marked,c);
            else if(star && on("starredMobBoundingBoxes")) boxes.put(marked,color("boxColor",1));
            if(mite || star && on("starredMobGlow")) outlines.put(marked,c);
            if(fel && on("felLine")) tracers.add(marked);
        }
    }
    private static boolean hideDrop(String n) {
        return n.startsWith("Superboom TNT") && on("hideSuperboomTNT") || n.startsWith("Blessing of ") && on("hideBlessing")
            || n.equals("Revive Stone") && on("hideReviveStone") || n.equals("Premium Flesh") && on("hidePremiumFlesh")
            || n.equals("Journal Entry") && on("hideJournalEntry");
    }
    private static boolean hideSkull(ItemStack head) {
        return switch(skulls.getOrDefault(texture(head),"")) {
            case "BLESSING" -> on("hideBlessing");
            case "REVIVE_STONE" -> on("hideReviveStone");
            case "PREMIUM_FLESH" -> on("hidePremiumFlesh");
            case "ABILITY_ORB","SUPPORT_ORB","DAMAGE_ORB" -> on("hideHealerOrbs");
            case "HEALER_FAIRY" -> on("hideHealerFairy");
            case "SOUL_WEAVER" -> on("hideSoulweaverSkulls");
            default -> false;
        };
    }
    static void draw() {
        boxes.forEach((e,c)->{
            if(!e.isAlive() || hidden.contains(e)) return;
            var box=e.getBoundingBox();
            if(e instanceof ArmorStand) box=net.minecraft.world.phys.AABB.ofSize(e.position().add(0,1.6,0),.65,.65,.65);
            Gizmos.cuboid(box.inflate(.03),GizmoStyle.stroke(c|0xff000000,2)).setAlwaysOnTop();
            if(tracers.contains(e)) {
                var camera=Minecraft.getInstance().gameRenderer.mainCamera();
                Gizmos.line(camera.position().add(new Vec3(camera.forwardVector())),box.getCenter(),c|0xff000000,1.5f).setAlwaysOnTop();
            }
        });
    }
}
