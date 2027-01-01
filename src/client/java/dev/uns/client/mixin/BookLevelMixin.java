package dev.uns.client.mixin;

import dev.uns.client.BookLevelOverlay;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GuiGraphicsExtractor.class)
abstract class BookLevelMixin {
    @ModifyArg(method="itemDecorations(Lnet/minecraft/client/gui/Font;Lnet/minecraft/world/item/ItemStack;IILjava/lang/String;)V",
        at=@At(value="INVOKE",target="Lnet/minecraft/client/gui/GuiGraphicsExtractor;itemCount(Lnet/minecraft/client/gui/Font;Lnet/minecraft/world/item/ItemStack;IILjava/lang/String;)V"),index=3)
    private int uns$bookQuantityY(Font font,ItemStack stack,int x,int y,String amount) {
        return BookLevelOverlay.countY(stack,y);
    }
    // The shorter overload delegates here: inject once, after the normal decorations.
    @Inject(method="itemDecorations(Lnet/minecraft/client/gui/Font;Lnet/minecraft/world/item/ItemStack;IILjava/lang/String;)V",at=@At("TAIL"))
    private void uns$bookLevel(Font font,ItemStack stack,int x,int y,String amount,CallbackInfo ci) {
        BookLevelOverlay.draw((GuiGraphicsExtractor)(Object)this,font,stack,x,y,amount);
    }
}
