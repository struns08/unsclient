package dev.uns.client;

import java.util.Arrays;
import java.util.IdentityHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;
import net.minecraft.client.Minecraft;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** Client-only name matching for the vanilla outline renderer. */
public final class EntityGlow {
    public static final String DEFAULT_NAMES="shellwise";
    private static String lastNames="";
    private static String[] names=new String[0];
    private static final Map<Entity,Boolean> cache=new IdentityHashMap<>();
    private static final Map<Entity,Boolean> visibilityCache=new IdentityHashMap<>();
    private static final Map<Entity,String> identified=new IdentityHashMap<>();
    private static int ticks;
    private static final Pattern LEVEL=Pattern.compile("^.*?\\[Lv\\s*\\d+\\]\\s*",Pattern.CASE_INSENSITIVE);
    private static final Pattern HEALTH=Pattern.compile("\\s+(?:[\\d,.]+[kmbt]?/)?[\\d,.]+[kmbt]?\\s*[❤♥\\uE010].*$",Pattern.CASE_INSENSITIVE);
    private static boolean skyblock;
    private EntityGlow() {}

    static void tick(Minecraft client) {
        cache.clear();
        visibilityCache.clear();
        skyblock=UnsClient.STATS.flag("entityGlow",false) && SkyblockContext.onSkyblock(client);
        String raw=UnsClient.STATS.textOption("glowNames",DEFAULT_NAMES);
        if(!raw.equals(lastNames)) {
            lastNames=raw;
            names=Arrays.stream(raw.split(",")).map(String::strip).map(s->s.toLowerCase(Locale.ROOT))
                .filter(s->!s.isEmpty()).toArray(String[]::new);
            identified.clear();
        }
        if(!skyblock || client.level==null || client.player==null || names.length==0) {
            identified.clear();return;
        }
        identified.keySet().removeIf(e->e.isRemoved() || !e.isAlive() || e.level()!=client.level);
        if(++ticks%5!=0) return;
        // Some server mobs have their name on a separate label. Identify the
        // living mob once and retain it until that mob unloads.
        for(var stand:client.level.getEntitiesOfClass(ArmorStand.class,client.player.getBoundingBox().inflate(64,32,64),
                s->s.isInvisible() && s.hasCustomName())) {
            String label=stand.getName().getString();
            if(!matchesName(label)) continue;
            LivingEntity nearest=null;
            double best=Double.MAX_VALUE;
            for(var mob:client.level.getEntitiesOfClass(LivingEntity.class,stand.getBoundingBox().inflate(.8,2,.8),
                    e->!(e instanceof ArmorStand) && e!=client.player && e.isAlive())) {
                double dx=stand.getX()-mob.getX(),dz=stand.getZ()-mob.getZ();
                double horizontal=dx*dx+dz*dz;
                if(horizontal>.8*.8 || stand.getY()<mob.getY()+.1) continue;
                double dy=stand.getY()-mob.getEyeY();
                double score=horizontal+dy*dy*.15;
                if(score<best) {best=score;nearest=mob;}
            }
            if(nearest!=null) identified.put(nearest,label);
        }
    }
    public static boolean matches(Entity entity) {
        var client=Minecraft.getInstance();
        if(!skyblock || !entity.level().isClientSide() || entity==client.player
            || !(entity instanceof LivingEntity) || entity instanceof ArmorStand || !entity.isAlive()) return false;
        if(names.length==0 || !visibleToCamera(entity)) return false;
        return cache.computeIfAbsent(entity,EntityGlow::matchesLabel);
    }
    public static boolean visibleToCamera(Entity entity) {
        return visibilityCache.computeIfAbsent(entity,EntityGlow::traceVisibility);
    }
    private static boolean traceVisibility(Entity entity) {
        var client=Minecraft.getInstance();
        var level=client.level;
        var viewer=client.getCameraEntity();
        if(level==null || viewer==null || entity.level()!=level) return false;

        Vec3 from=client.gameRenderer.mainCamera().position();
        AABB box=entity.getBoundingBox();
        double widthX=box.maxX-box.minX,widthZ=box.maxZ-box.minZ;
        double insetX=Math.min(.01,widthX*.1),insetZ=Math.min(.01,widthZ*.1);
        double centerX=(box.minX+box.maxX)*.5,centerZ=(box.minZ+box.maxZ)*.5;
        double height=box.maxY-box.minY;
        // Sample the entity body to avoid outlining fully occluded custom-name mobs.
        for(double fraction:new double[]{.2,.5,.8})
            if(clearRay(level,viewer,from,new Vec3(centerX,box.minY+height*fraction,centerZ))) return true;
        double middleY=box.minY+height*.5;
        for(double x:new double[]{box.minX+insetX,box.maxX-insetX}) {
            for(double z:new double[]{box.minZ+insetZ,box.maxZ-insetZ}) {
                if(clearRay(level,viewer,from,new Vec3(x,middleY,z))) return true;
            }
        }
        return false;
    }
    private static boolean clearRay(net.minecraft.world.level.Level level,Entity viewer,Vec3 from,Vec3 to) {
        return level.clip(new ClipContext(from,to,ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,viewer))
            .getType()==HitResult.Type.MISS;
    }
    private static boolean matchesLabel(Entity entity) {
        if(entity.hasCustomName() && entity.getCustomName()!=null && matchesName(entity.getCustomName().getString())) return true;
        String label=identified.get(entity);
        return matchesName(entity.getName().getString()) || (label!=null && matchesName(label));
    }
    private static boolean matchesName(String raw) {
        String name=raw.replaceAll("§.","").strip();
        name=LEVEL.matcher(name).replaceFirst("");
        name=HEALTH.matcher(name).replaceFirst("").strip().toLowerCase(Locale.ROOT);
        boolean exact=UnsClient.STATS.flag("glowExact",false);
        for(String target:names) if(exact?name.equals(target):name.contains(target)) return true;
        return false;
    }
    public static int color() {
        return VisualFeatures.color(UnsClient.STATS.option("entityColor",7,VisualFeatures.PALETTE.length)) & 0xffffff;
    }
}
