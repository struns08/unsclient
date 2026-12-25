package dev.uns.client;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import net.azureaaron.renderchest.api.CustomGlowCallback;
import net.azureaaron.renderchest.api.GlowConstants;
import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;
import net.fabricmc.fabric.api.event.Event;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.monster.Enderman;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import tech.thatgravyboat.skyblockapi.api.location.LocationAPI;
import tech.thatgravyboat.skyblockapi.api.location.SkyBlockIsland;

/** First match wins. A broad Glow rule must never reveal an outlined mob through terrain. */
public enum EntityGlow {
    GHOST("ghostOutline",0),
    ZEALOT("zealotOutline",3),
    OUTLINE("customOutline",4),
    GLOW("glow",7);

    public static final RenderStateDataKey<Boolean> INVISIBLE_OUTLINE=RenderStateDataKey.create(()->"Uns invisible mob outline");
    private static final List<EntityGlow> active=new ArrayList<>();
    private static final Map<Mob,EntityGlow> cache=new IdentityHashMap<>();
    private static final Map<Mob,String> labels=new IdentityHashMap<>();
    private static final Map<Entity,Boolean> visibilityCache=new IdentityHashMap<>();
    private static boolean dwarven,end;
    private static int ticks;

    final String enabledKey,namesKey,typesKey,exactKey,colorKey,defaultNames;
    final int defaultColor;
    private final MobFilter filter=new MobFilter();
    private int color;

    EntityGlow(String key,int defaultColor) {
        // Preserve Entity Glow's saved names, color, match mode and switch.
        boolean legacy=key.equals("glow");
        enabledKey=legacy?"entityGlow":key;
        colorKey=legacy?"entityColor":key+"Color";
        defaultNames=legacy?"shellwise":"";
        namesKey=key+"Names";
        typesKey=key+"Types";
        exactKey=key+"Exact";
        this.defaultColor=defaultColor;
    }

    static EntityGlow module(int index) {
        return switch(index) {
            case 12 -> GHOST;
            case 28 -> ZEALOT;
            case 17 -> GLOW;
            case 60 -> OUTLINE;
            default -> throw new IllegalArgumentException("Unknown highlight module "+index);
        };
    }

    static void init() {
        // Render Chest stops at the first nonzero answer, including Skyblocker's REMOVE_GLOW.
        var phase=Identifier.fromNamespaceAndPath("uns","mob_highlights");
        CustomGlowCallback.EVENT.addPhaseOrdering(phase,Event.DEFAULT_PHASE);
        CustomGlowCallback.EVENT.register(phase,(entity,state)->{
            int dungeon=dev.uns.client.dungeon.DungeonManager.glow(entity);
            if(dungeon!=0) {state.outlineColor=dungeon;return GlowConstants.NO_GLOW;}
            int diana=Diana.highlight(entity);
            if(diana!=0) {state.outlineColor=diana;return GlowConstants.NO_GLOW;}
            EntityGlow effect=match(entity);
            return effect==null?GlowConstants.NO_GLOW:effect.applyTo(state);
        });
    }

    // Render Chest calls this at the end of EntityRenderer.extractRenderState in 26.3.
    private int applyTo(EntityRenderState state) {
        if(this==GLOW) {
            state.outlineColor=color;
            return GlowConstants.NO_GLOW;
        }
        // Only the depth-tested outline pass should receive this color.
        state.outlineColor=EntityRenderState.NO_OUTLINE;
        if(state.isInvisible) state.setData(INVISIBLE_OUTLINE,true);
        return color;
    }

    public static boolean shouldOutline(Entity entity) {
        EntityGlow effect=match(entity);
        return effect!=null && effect!=GLOW;
    }

    boolean enabled() {return UnsClient.STATS.flag(enabledKey,false);}
    boolean custom() {return this==OUTLINE || this==GLOW;}
    void reset() {
        var stats=UnsClient.STATS;
        stats.setOption(colorKey,defaultColor);
        if(!custom()) return;
        stats.setTextOption(namesKey,defaultNames);
        stats.setTextOption(typesKey,"");
        stats.setFlag(exactKey,false);
    }

    static void tick(Minecraft client) {
        cache.clear();
        visibilityCache.clear();
        active.clear();
        if(client.player==null) {
            labels.clear();
            return;
        }
        var stats=UnsClient.STATS;
        boolean needLabels=false;
        for(EntityGlow rule:values()) {
            if(!rule.enabled()) continue;
            if(rule.custom()) {
                rule.filter.update(stats.textOption(rule.namesKey,rule.defaultNames),stats.textOption(rule.typesKey,""),
                    stats.flag(rule.exactKey,false));
                if(!rule.filter.hasNames() && !rule.filter.hasTypes()) continue;
                needLabels|=rule.filter.hasNames();
            }
            rule.color=VisualFeatures.color(stats.option(rule.colorKey,rule.defaultColor,VisualFeatures.PALETTE.length));
            active.add(rule);
        }
        if(active.isEmpty() || !SkyblockContext.onSkyblock(client)) {
            active.clear();
            labels.clear();
            return;
        }
        var island=LocationAPI.INSTANCE.getIsland();
        dwarven=island==SkyBlockIsland.DWARVEN_MINES || (island==null && CommissionMarkers.inDwarven(client));
        end=island==SkyBlockIsland.THE_END || (island==null && switch(SkyblockContext.area(client)) {
            case "The End","Dragon's Nest","Zealot Bruiser Hideout","Void Sepulture" -> true;
            default -> false;
        });
        needLabels|=end && active.contains(ZEALOT);
        if(!needLabels) labels.clear();
        else if(++ticks%4==1) refreshLabels(client);
    }

    private static void refreshLabels(Minecraft client) {
        // Hypixel often uses an invisible armor stand for the name and health bar.
        labels.clear();
        for(var stand:client.level.getEntitiesOfClass(ArmorStand.class,client.player.getBoundingBox().inflate(64,32,64),
                s->s.isInvisible() && s.hasCustomName())) {
            String label=MobFilter.cleanName(stand.getName().getString());
            if(active.stream().noneMatch(rule->rule.custom()?rule.filter.matchesName(label)
                    :rule==ZEALOT && end && label.contains("zealot"))) continue;
            Mob nearest=null;
            double best=Double.MAX_VALUE;
            for(var mob:client.level.getEntitiesOfClass(Mob.class,stand.getBoundingBox().inflate(.8,2,.8),Entity::isAlive)) {
                double dx=stand.getX()-mob.getX(),dz=stand.getZ()-mob.getZ();
                double horizontal=dx*dx+dz*dz;
                if(horizontal>.8*.8 || stand.getY()<mob.getY()+.1) continue;
                double dy=stand.getY()-mob.getEyeY();
                double score=horizontal+dy*dy*.15;
                if(score<best) {best=score;nearest=mob;}
            }
            if(nearest!=null) labels.put(nearest,label);
        }
    }

    private static EntityGlow match(Entity entity) {
        if(active.isEmpty() || !(entity instanceof Mob mob) || entity.level()!=Minecraft.getInstance().level
                || !entity.isAlive()) return null;
        if(!cache.containsKey(mob)) cache.put(mob,findMatch(mob));
        return cache.get(mob);
    }

    private static EntityGlow findMatch(Mob mob) {
        String label=labels.getOrDefault(mob,"");
        String name=null,type=null;
        for(EntityGlow rule:active) {
            if(rule==GHOST && dwarven && mob instanceof Creeper creeper
                    && (creeper.isPowered() || creeper.isInvisible())) return rule;
            if(rule==ZEALOT && end && mob instanceof Enderman man) {
                // SkyHanni's health and carried-block checks also work beyond label range.
                float hp=man.getMaxHealth();
                var block=man.getCarriedBlock();
                if(hp==13_000 || hp==65_000 || hp==4*13_000 || hp==4*65_000
                    || (block!=null && (block.is(Blocks.END_PORTAL_FRAME) || block.is(Blocks.ENDER_CHEST)))
                    || label.contains("zealot") || MobFilter.cleanName(man.getName().getString()).contains("zealot")) return rule;
            }
            if(!rule.custom()) continue;
            if(rule.filter.hasTypes()) {
                if(type==null) type=BuiltInRegistries.ENTITY_TYPE.getKey(mob.getType()).toString();
                if(rule.filter.matchesType(type)) return rule;
            }
            if(rule.filter.hasNames()) {
                if(name==null) name=MobFilter.cleanName(mob.getName().getString());
                if(rule.filter.matchesName(name) || rule.filter.matchesName(label)) return rule;
            }
        }
        return null;
    }

    // Only Slayer Assist still uses the original camera visibility check.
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
}
