package me.bleento.legit.client.util;

import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.decoration.ArmorStandEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.math.Box;

import java.awt.Color;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;

public class RenderLivingEntityHelper {

    private static final Map<LivingEntity, Color> entityColorMap = new ConcurrentHashMap<>();
    private static final Map<LivingEntity, Supplier<Boolean>> entityColorCondition = new ConcurrentHashMap<>();
    private static final Map<LivingEntity, Supplier<Boolean>> entityNoHurtTimeCondition = new ConcurrentHashMap<>();

    private static final Set<Integer> starredMobIds = new HashSet<>();

    public static boolean areMobsHighlighted = true;
    public static boolean globalGlow = false;

    public static void onEntityLoaded(Entity entity) {
        if (MinecraftClient.getInstance().world == null) return;

        if (entity instanceof ArmorStandEntity && nameMatches(entity, "✯")) {
            Box box = entity.getBoundingBox().expand(1.0, 3.0, 1.0).offset(0, -2.0, 0);

            findAndCacheOwner(box, entity);
        }

        else if (entity instanceof LivingEntity && !(entity instanceof ArmorStandEntity) && !(entity instanceof PlayerEntity)) {
            Box box = entity.getBoundingBox().expand(1.0, 3.0, 1.0).offset(0, 2.0, 0);

            List<ArmorStandEntity> tags = MinecraftClient.getInstance().world.getEntitiesByClass(
                    ArmorStandEntity.class,
                    box,
                    e -> nameMatches(e, "✯")
            );

            if (!tags.isEmpty()) {
                starredMobIds.add(entity.getId());
            }
        }
    }

    private static void findAndCacheOwner(Box box, Entity nameTag) {
        List<LivingEntity> nearby = MinecraftClient.getInstance().world.getEntitiesByClass(
                LivingEntity.class,
                box,
                e -> !(e instanceof ArmorStandEntity) && !(e instanceof PlayerEntity)
        );

        // Find the closest mob to the nametag
        nearby.stream()
                .min(Comparator.comparingDouble(e -> e.squaredDistanceTo(nameTag)))
                .ifPresent(mob -> starredMobIds.add(mob.getId()));
    }

    public static void setEntityColor(LivingEntity entity, Color color, Supplier<Boolean> condition) {
        if (color == null || condition == null)
            return;
        entityColorMap.put(entity, color);
        entityColorCondition.put(entity, condition);
    }

    public static void removeEntityColor(LivingEntity entity) {
        entityColorMap.remove(entity);
        entityColorCondition.remove(entity);
    }

    public static void setEntityNoHurtTime(LivingEntity entity, Supplier<Boolean> condition) {
        if (condition == null)
            return;
        entityNoHurtTimeCondition.put(entity, condition);
    }

    public static boolean shouldGlow(Entity entity) {
        if (!areMobsHighlighted)
            return false;
        if (!(entity instanceof LivingEntity living))
            return false;

        // Global override for testing/simple mode
        if (globalGlow)
            return true;

        // 1. Direct name check (Old method - keeps working if name is on the mob itself)
        if (nameMatches(entity, "✯")) {
            return true;
        }

        // 2. Proximity check (New method - checks if we found a name tag above this mob)
        if (starredMobIds.contains(entity.getId())) {
            return true;
        }

        if (entityColorMap.containsKey(living)) {
            Supplier<Boolean> condition = entityColorCondition.get(living);
            return condition != null && condition.get();
        }
        return false;
    }

    public static Integer getEntityGlowColor(Entity entity) {
        if (!shouldGlow(entity))
            return null;

        if (entity instanceof LivingEntity living && entityColorMap.containsKey(living)) {
            Color color = entityColorMap.get(living);
            return color != null ? color.getRGB() : null;
        }

        // Fallback for global glow or starred mobs
        return Color.CYAN.getRGB();
    }

    public static boolean shouldBlockHurtTime(LivingEntity entity) {
        if (!areMobsHighlighted)
            return false;
        Supplier<Boolean> condition = entityNoHurtTimeCondition.get(entity);
        return condition != null && condition.get();
    }

    private static boolean nameMatches(Entity entity, String string) {
        Text nameText = entity.getCustomName();
        String name;

        if (nameText != null) {
            name = nameText.getString();
        } else {
            name = entity.getName().getString();
        }

        String lower = name.toLowerCase(Locale.ROOT);
        return lower.contains(string.toLowerCase(Locale.ROOT));
    }
}