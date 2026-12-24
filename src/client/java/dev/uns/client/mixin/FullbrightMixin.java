package dev.uns.client.mixin;

import dev.uns.client.UnsClient;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightmapRenderStateExtractor;
import net.minecraft.client.renderer.state.LightmapRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Brighten the rendered world without changing saved brightness or adding effects. */
@Mixin(LightmapRenderStateExtractor.class)
abstract class FullbrightMixin {
    @Inject(method="extract",at=@At("RETURN"))
    private void uns$fullbright(LightmapRenderState state,float partialTick,CallbackInfo ci) {
        if(!state.needsUpdate || Minecraft.getInstance().level==null
                || !UnsClient.STATS.flag("fullbright",false)) return;
        state.ambientColor=LightmapRenderStateExtractor.WHITE;
    }
}
