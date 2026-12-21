package com.ihanuat.client.utils;

import java.util.List;
import net.minecraft.world.entity.Entity;

public class ESPHelper {

    public static final List<String> GLOWING_NAME_SUBSTRINGS = List.of("shellwise");
    public static boolean shouldGlow(Entity entity) {
        String name = entity.getName().getString().toLowerCase();
        return GLOWING_NAME_SUBSTRINGS.stream().anyMatch(substring -> name.contains(substring.toLowerCase()));
    }
}
