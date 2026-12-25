package dev.uns.client.mixin;

import dev.uns.client.ExperimentSolver;
import dev.uns.client.CommissionMarkers;
import dev.uns.client.CommissionHighlight;
import dev.uns.client.ItemRarity;
import dev.uns.client.Slayers;
import dev.uns.client.StoragePreview;
import dev.uns.client.SackValueHud;
import dev.uns.client.HotmHelper;
import dev.uns.client.DrillFuelAlerts;
import dev.uns.client.DungeonTerminals;
import dev.uns.client.dungeon.DungeonMenus;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.item.ItemStack;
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
        DungeonTerminals.update((AbstractContainerScreen<?>)(Object)this);
        DungeonMenus.update((AbstractContainerScreen<?>)(Object)this);
        CommissionMarkers.screenOpened(Minecraft.getInstance(),(AbstractContainerScreen<?>)(Object)this);
    }
    @Inject(method="extractSlot",at=@At("TAIL"))
    private void uns$draw(GuiGraphicsExtractor g,Slot slot,int x,int y,CallbackInfo ci) {
        ExperimentSolver.draw(g,slot);
        DungeonMenus.drawSlot(g,(AbstractContainerScreen<?>)(Object)this,slot);
        DungeonTerminals.draw(g,(AbstractContainerScreen<?>)(Object)this,slot);
        HotmHelper.drawSlot(g,(AbstractContainerScreen<?>)(Object)this,slot);
    }
    @Inject(method="extractTooltip",at=@At("TAIL"))
    private void uns$storagePreview(GuiGraphicsExtractor g,int x,int y,CallbackInfo ci) {
        StoragePreview.draw(g,(AbstractContainerScreen<?>)(Object)this,hoveredSlot,x,y);
    }
    @Inject(method="extractSlot",at=@At("HEAD"),cancellable=true)
    private void uns$rarity(GuiGraphicsExtractor g,Slot slot,int x,int y,CallbackInfo ci) {
        if(DungeonTerminals.hide((AbstractContainerScreen<?>)(Object)this,slot)) {ci.cancel();return;}
        ItemRarity.draw(g,(AbstractContainerScreen<?>)(Object)this,slot);
        Slayers.drawReward(g,(AbstractContainerScreen<?>)(Object)this,slot);
        CommissionHighlight.draw(g,(AbstractContainerScreen<?>)(Object)this,slot);
        SackValueHud.drawSlot(g,(AbstractContainerScreen<?>)(Object)this,slot);
    }
    @Redirect(method="extractSlot",at=@At(value="INVOKE",target="Lnet/minecraft/client/gui/GuiGraphicsExtractor;itemDecorations(Lnet/minecraft/client/gui/Font;Lnet/minecraft/world/item/ItemStack;IILjava/lang/String;)V"))
    private void uns$drillFuelNumber(GuiGraphicsExtractor g,Font font,ItemStack stack,int x,int y,String amount) {
        String fuel=DrillFuelAlerts.itemDecoration(stack);
        g.itemDecorations(font,stack,x,y,fuel==null?amount:fuel);
    }
    @Inject(method="slotClicked(Lnet/minecraft/world/inventory/Slot;IILnet/minecraft/world/inventory/ContainerInput;)V",
        at=@At("HEAD"),cancellable=true)
    private void uns$click(Slot slot,int id,int button,ContainerInput input,CallbackInfo ci) {
        var screen=(AbstractContainerScreen<?>)(Object)this;
        if(DungeonTerminals.block(screen,slot,button) || DungeonMenus.block(screen,slot)) {ci.cancel();return;}
        if(ExperimentSolver.block(slot)) {ci.cancel();return;}
        ExperimentSolver.click(slot);
    }
}
