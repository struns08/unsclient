package dev.uns.client.mixin;

import dev.uns.client.UnsClient;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.client.gui.Hud;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(Hud.class)
abstract class ThirdPersonCrosshairMixin {
    @Redirect(method="extractCrosshair",at=@At(value="INVOKE",
        target="Lnet/minecraft/client/Options;getCameraType()Lnet/minecraft/client/CameraType;"))
    private CameraType uns$showThirdPersonCrosshair(Options options) {
        CameraType camera=options.getCameraType();
        var client=Minecraft.getInstance();
        if(!camera.isFirstPerson() && client.player!=null
            && UnsClient.STATS.flag("hideThirdPerson",false)
            && UnsClient.STATS.flag("thirdPersonCrosshair",false))
            return CameraType.FIRST_PERSON;
        return camera;
    }
}
