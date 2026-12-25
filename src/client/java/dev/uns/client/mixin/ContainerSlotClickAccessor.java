package dev.uns.client.mixin;

import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(AbstractContainerScreen.class)
public interface ContainerSlotClickAccessor {
    @Accessor("hoveredSlot") Slot uns$hoveredSlot();
    @Accessor("leftPos") int uns$leftPos();
    @Accessor("imageWidth") int uns$imageWidth();
    @Accessor("topPos") int uns$topPos();
    @Accessor("imageHeight") int uns$imageHeight();
    @Invoker("slotClicked") void uns$slotClicked(Slot slot,int id,int button,ContainerInput action);
}
