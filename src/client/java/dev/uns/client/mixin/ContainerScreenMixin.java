package dev.uns.client.mixin;

import dev.uns.client.ExperimentSolver;
import dev.uns.client.CommissionMarkers;
import dev.uns.client.CommissionHighlight;
import dev.uns.client.ItemRarity;
import dev.uns.client.ItemLock;
import dev.uns.client.Slayers;
import dev.uns.client.StoragePreview;
import dev.uns.client.SackValueHud;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(AbstractContainerScreen.class)
abstract class ContainerScreenMixin {
    @Shadow protected Slot hoveredSlot;
    @Inject(method="extractContents",at=@At("HEAD"))
    private void uns$update(GuiGraphicsExtractor g,int x,int y,float delta,CallbackInfo ci) {
        ExperimentSolver.update((AbstractContainerScreen<?>)(Object)this);
        CommissionMarkers.screenOpened(Minecraft.getInstance(),(AbstractContainerScreen<?>)(Object)this);
    }
    @Inject(method="extractSlot",at=@At("TAIL"))
    private void uns$draw(GuiGraphicsExtractor g,Slot slot,int x,int y,CallbackInfo ci) {
        ExperimentSolver.draw(g,slot);
    }
    @Inject(method="extractTooltip",at=@At("TAIL"))
    private void uns$storagePreview(GuiGraphicsExtractor g,int x,int y,CallbackInfo ci) {
        StoragePreview.draw(g,(AbstractContainerScreen<?>)(Object)this,hoveredSlot,x,y);
    }
    @Inject(method="extractSlot",at=@At("HEAD"))
    private void uns$rarity(GuiGraphicsExtractor g,Slot slot,int x,int y,CallbackInfo ci) {
        ItemRarity.draw(g,(AbstractContainerScreen<?>)(Object)this,slot);
        Slayers.drawReward(g,(AbstractContainerScreen<?>)(Object)this,slot);
        ItemLock.drawSlot(g,slot,x,y);
        CommissionHighlight.draw(g,(AbstractContainerScreen<?>)(Object)this,slot);
        SackValueHud.drawSlot(g,(AbstractContainerScreen<?>)(Object)this,slot);
    }
    @Inject(method="slotClicked(Lnet/minecraft/world/inventory/Slot;IILnet/minecraft/world/inventory/ContainerInput;)V",
        at=@At("HEAD"),cancellable=true)
    private void uns$click(Slot slot,int id,int button,ContainerInput input,CallbackInfo ci) {
        var player=Minecraft.getInstance().player;
        if(ItemLock.blockContainerDrop(slot,id,input,player==null?net.minecraft.world.item.ItemStack.EMPTY:player.containerMenu.getCarried())) {ci.cancel();return;}
        if(ExperimentSolver.block(slot)) {ci.cancel();return;}
        ExperimentSolver.click(slot);
    }
}
