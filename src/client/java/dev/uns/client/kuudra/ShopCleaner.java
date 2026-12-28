// Adapted from NoFrills cf4c6d8 (GPL-3.0); see META-INF/licenses/NoFrills-GPL-3.0.txt.
package dev.uns.client.kuudra;

import dev.uns.client.kuudra.KuudraCompat.*;

import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Items;

import java.util.List;

public class ShopCleaner {
    public static final Feature instance = new Feature("shopCleaner");

    private static final List<String> garbageList = List.of(
            "Cannoneer",
            "Crowd Control",
            "Support",
            "Steady Hands",
            "Mining Frenzy",
            "Bomberman",
            "Auto Revive",
            "Elle's"
    );

    public static void onSlot(SlotUpdateEvent event) {
        if (instance.isActive() && Utils.isInKuudra() && event.title.equals("Perk Menu")) {
            if (event.isInventory || event.stack.getItem().equals(Items.STAINED_GLASS_PANE.black())) {
                return;
            }
            String name = Utils.toPlain(event.stack.getHoverName());
            for (String garbage : garbageList) {
                if (name.startsWith(garbage)) {
                    Slot slot = event.handler.getSlot(event.slotId);
                    SlotOptions.setDisabled(slot, true);
                    SlotOptions.setSpoofed(slot, SlotOptions.BACKGROUND);
                }
            }
        }
    }
}
