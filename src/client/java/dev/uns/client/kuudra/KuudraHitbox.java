// Adapted from NoFrills cf4c6d8 (GPL-3.0); see META-INF/licenses/NoFrills-GPL-3.0.txt.
package dev.uns.client.kuudra;

import dev.uns.client.kuudra.KuudraCompat.*;

import net.minecraft.world.entity.monster.cubemob.MagmaCube;

public class KuudraHitbox {
    public static final Feature instance = new Feature("kuudraHitbox");

    public static final SettingColor color = new SettingColor(RenderColor.fromHex(0xffff00), "color", instance.key());

    public static void onRender(WorldRenderEvent event) {
        if (instance.isActive() && Utils.isInKuudra()) {
            MagmaCube kuudra = KuudraUtil.getKuudraEntity();
            if (kuudra != null) {
                event.drawOutline(Utils.getLerpedBox(kuudra, event.delta()), false, color.value());
            }
        }
    }
}