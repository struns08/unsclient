package dev.uns.client.mixin;

import dev.uns.client.*;
import net.minecraft.client.renderer.entity.CreeperRenderer;
import net.minecraft.client.renderer.entity.state.CreeperRenderState;
import net.minecraft.world.entity.monster.Creeper;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(CreeperRenderer.class)
abstract class GhostRendererMixin {
    @Inject(method="extractRenderState(Lnet/minecraft/world/entity/monster/Creeper;Lnet/minecraft/client/renderer/entity/state/CreeperRenderState;F)V",at=@At("TAIL"))
    private void uns$ghost(Creeper entity,CreeperRenderState state,float tick,CallbackInfo ci) {
        boolean ghost=VisualFeatures.ghost(entity);
        if(ghost) {
            state.isInvisible=true;
            state.isInvisibleToPlayer=true;
            state.outlineColor=0xff000000 | VisualFeatures.ghostColor();
        }
    }
}
