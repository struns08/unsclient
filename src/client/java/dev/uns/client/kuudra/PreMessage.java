// Adapted from NoFrills cf4c6d8 (GPL-3.0); see META-INF/licenses/NoFrills-GPL-3.0.txt.
package dev.uns.client.kuudra;

import dev.uns.client.kuudra.KuudraCompat.*;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

public class PreMessage {
    public static final Feature instance = new Feature("preMessage");

    private static int missingTicks = 20;

    public static void onTick(ServerTickEvent event) {
        if (instance.isActive() && Utils.isInKuudra() && KuudraUtil.getCurrentPhase().equals(KuudraUtil.Phase.Collect)) {
            if (missingTicks > 0) {
                missingTicks--;
                if (missingTicks == 0) {
                    var supplies = Utils.getEntities().stream().filter(KuudraUtil::isSupplyCrateEntity).map(Entity::position).toList();
                    String missing = KuudraRules.missing(KuudraUtil.getPreSpot(), supplies);
                    if (!missing.isEmpty()) Utils.sendMessage("/pc " + missing);
                }
            }
        }
    }

    public static void onJoin(ServerJoinEvent event) {
        missingTicks = 20;
    }
}
