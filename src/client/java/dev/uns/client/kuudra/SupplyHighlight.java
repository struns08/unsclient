// Adapted from NoFrills cf4c6d8 (GPL-3.0); see META-INF/licenses/NoFrills-GPL-3.0.txt.
package dev.uns.client.kuudra;

import dev.uns.client.kuudra.KuudraCompat.*;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

public class SupplyHighlight {
    public static final Feature instance = new Feature("supplyHighlight");

    public static final SettingColor color = new SettingColor(new RenderColor(0, 255, 255, 170), "color", instance);

    private static final EntityCache cache = new EntityCache();

    public static void onTick(WorldTickEvent event) {
        if (instance.isActive() && Utils.isInKuudra()) {
            Utils.getEntities().stream().filter(KuudraUtil::isSupplyCrateEntity).forEach(cache::add);
        }
    }

    public static void onRender(WorldRenderEvent event) {
        if (instance.isActive() && !cache.empty() && KuudraUtil.getCurrentPhase().equals(KuudraUtil.Phase.Collect)) {
            for (Entity supply : cache.get()) {
                float delta = event.delta();
                Vec3 pos = supply.getPosition(delta);
                float yaw = supply.getViewXRot(delta);
                Vec3 supplyPos = new Vec3(
                        pos.x + (3.7 * Math.cos((yaw + 130) * (Math.PI / 180))),
                        75,
                        pos.z + (3.7 * Math.sin((yaw + 130) * (Math.PI / 180)))
                );
                event.drawBeam(supplyPos, 256, false, color.value());
            }
        }
    }
}
