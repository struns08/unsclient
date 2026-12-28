// Adapted from NoFrills cf4c6d8 (GPL-3.0); see META-INF/licenses/NoFrills-GPL-3.0.txt.
package dev.uns.client.kuudra;

import dev.uns.client.kuudra.KuudraCompat.*;

import net.minecraft.sounds.SoundEvents;

import static dev.uns.client.kuudra.KuudraUtil.PickupSpot.*;

public class CratePriority {
    public static final Feature instance = new Feature("cratePriority");

    private static void announce(String message) {
        HudManager.setCustomTitle("§e" + message, 100);
        Utils.playSound(SoundEvents.NOTE_BLOCK_PLING, 1.0f, 0.0f);
        Utils.infoFormat("§eCrate Priority: {}.", message);
    }

    private static KuudraUtil.SpotType getPreType() {
        KuudraUtil.PickupSpot spot = KuudraUtil.getPreSpot();
        if (spot != null) {
            if (spot.equals(Triangle)) return KuudraUtil.SpotType.Triangle;
            if (spot.equals(X)) return KuudraUtil.SpotType.X;
            if (spot.equals(Equals)) return KuudraUtil.SpotType.Equals;
            if (spot.equals(Slash)) return KuudraUtil.SpotType.Slash;
        }
        return KuudraUtil.SpotType.None;
    }

    public static void onPartyMsg(PartyChatMsgEvent event) {
        if (instance.isActive() && Utils.isInKuudra() && KuudraUtil.getCurrentPhase().equals(KuudraUtil.Phase.Collect)) {
            String action = KuudraRules.priority(KuudraUtil.getPreSpot(), event.message);
            if (!action.isEmpty()) announce(action);
        }
    }
}
