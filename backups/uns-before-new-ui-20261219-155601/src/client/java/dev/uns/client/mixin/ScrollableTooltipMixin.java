package dev.uns.client.mixin;

import dev.uns.client.TooltipScroll;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipPositioner;
import net.minecraft.resources.Identifier;
import java.util.List;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GuiGraphicsExtractor.class)
abstract class ScrollableTooltipMixin {
    @Inject(method="tooltip",at=@At("HEAD"),cancellable=true)
    private void uns$scrollTooltip(Font font,List<ClientTooltipComponent> lines,int x,int y,
            ClientTooltipPositioner positioner,Identifier style,boolean extra,CallbackInfo ci) {
        if(TooltipScroll.render((GuiGraphicsExtractor)(Object)this,font,lines,x,y,positioner,style,extra)) ci.cancel();
    }
}
