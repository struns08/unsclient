package dev.uns.client.mixin;

import dev.uns.client.ItemRarity;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.Hud;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Hud.class)
abstract class HotbarRarityMixin {
    @Inject(method="extractSlot",at=@At("HEAD"))
    private void uns$rarity(GuiGraphicsExtractor g,int x,int y,DeltaTracker delta,Player player,ItemStack stack,int seed,CallbackInfo ci) {
        ItemRarity.hotbar(g,stack,x,y);
    }
}
