package dev.uns.client.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.uns.client.CustomHotbar;
import dev.uns.client.ItemRarity;
import dev.uns.client.DrillFuelAlerts;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.Hud;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.Font;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.LivingEntity;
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

    @WrapOperation(method="extractSlot",at=@At(value="INVOKE",
        target="Lnet/minecraft/client/gui/GuiGraphicsExtractor;item(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/item/ItemStack;III)V"))
    private void uns$fitIcon(GuiGraphicsExtractor g, LivingEntity player, ItemStack stack, int x, int y, int seed,
                             Operation<Void> original) {
        float scale = CustomHotbar.enabled() ? CustomHotbar.iconScale() : 1f;
        if (scale == 1f) {
            original.call(g,player,stack,x,y,seed);
            return;
        }
        var pose = g.pose();
        pose.pushMatrix().translate(x+8,y+8).scale(scale).translate(-x-8,-y-8);
        try {
            original.call(g,player,stack,x,y,seed);
        } finally {
            pose.popMatrix();
        }
    }

    @WrapOperation(method="extractSlot",at=@At(value="INVOKE",
        target="Lnet/minecraft/client/gui/GuiGraphicsExtractor;itemDecorations(Lnet/minecraft/client/gui/Font;Lnet/minecraft/world/item/ItemStack;II)V"))
    private void uns$drillFuelNumber(GuiGraphicsExtractor g, Font font, ItemStack stack, int x, int y,
                                     Operation<Void> original) {
        String decoration = DrillFuelAlerts.itemDecoration(stack);
        float scale = 1f;
        if (CustomHotbar.enabled()) {
            String label = decoration == null ? Integer.toString(stack.getCount()) : decoration;
            scale = Math.min(1f, 16f / Math.max(1, font.width(label)));
        }
        boolean scaled = scale < 1f;
        var pose = g.pose();
        if (scaled) {
            pose.pushMatrix().translate(x+16,y+16).scale(scale).translate(-x-16,-y-16);
        }
        try {
            if (decoration == null) original.call(g,font,stack,x,y);
            else g.itemDecorations(font,stack,x,y,decoration);
        } finally {
            if (scaled) pose.popMatrix();
        }
    }
}
