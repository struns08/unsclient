package me.bleento.legit.client.assets;

import me.bleento.legit.client.controllers.MiningController;
import me.bleento.legit.client.controllers.PlayerController;
import net.minecraft.screen.slot.SlotActionType;

public class Sequences {
    public static final Runnable[] PETSWAP_SEQUENCE_RED_SAND = new Runnable[] {
            () -> PlayerController.hotbarSelectSlot(MiningController.rodSlot),
            () -> PlayerController.attack(false),
            () -> PlayerController.use(true),
            () -> PlayerController.use(false),
            () -> PlayerController.hotbarSelectSlot(MiningController.drillSlot),
            () -> PlayerController.use(true),
            () -> PlayerController.use(false),
            () -> PlayerController.hotbarSelectSlot(MiningController.shovelSlot),
            () -> PlayerController.attack(true)
    };
    public static final Runnable[] NORMAL_SEQUENCE_RED_SAND = new Runnable[] {
            () -> PlayerController.hotbarSelectSlot(MiningController.drillSlot),
            () -> PlayerController.attack(false),
            () -> PlayerController.use(true),
            () -> PlayerController.use(false),
            () -> PlayerController.hotbarSelectSlot(MiningController.shovelSlot),
            () -> PlayerController.attack(true)
    };
    public static final Runnable[] PETSWAP_SEQUENCE_END_STONE = new Runnable[] {
            () -> PlayerController.hotbarSelectSlot(MiningController.rodSlot),
            () -> PlayerController.attack(false),
            () -> PlayerController.use(true),
            () -> PlayerController.use(false),
            () -> PlayerController.hotbarSelectSlot(MiningController.drillSlot),
            () -> PlayerController.use(true),
            () -> PlayerController.use(false),
            () -> PlayerController.attack(true)
    };
    public static final Runnable[] NORMAL_SEQUENCE_END_STONE = new Runnable[] {
            () -> PlayerController.hotbarSelectSlot(MiningController.drillSlot),
            () -> PlayerController.attack(false),
            () -> PlayerController.use(true),
            () -> PlayerController.use(false),
            () -> PlayerController.attack(true)
    };
    public static final Runnable[] REFUEL_SEQUENCE = new Runnable[] {
            () -> PlayerController.executeCommand("/call jotraeline"), //Should add wait until container gets open
            () -> PlayerController.clickSlot(MiningController.drillSlot, 0, SlotActionType.QUICK_MOVE),
            () -> PlayerController.clickSlot(PlayerController.getItemsSlot(MiningController.fuels), 0, SlotActionType.QUICK_MOVE),
            () -> PlayerController.clickSlot(PlayerController.findSlot("drill anvil"), 0, SlotActionType.QUICK_MOVE),
            () -> PlayerController.minecraftClient.setScreen(null),
            () -> MiningController.handleSlots()
    };

}
