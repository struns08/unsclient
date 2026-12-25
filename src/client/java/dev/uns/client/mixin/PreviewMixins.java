package dev.uns.client.mixin;

import com.mojang.blaze3d.platform.FramerateLimitTracker;
import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.platform.Window;
import org.spongepowered.asm.mixin.injection.ModifyArgs;
import org.spongepowered.asm.mixin.injection.invoke.arg.Args;
import com.mojang.blaze3d.platform.SDLEventHandler;
import net.minecraft.client.CloudStatus;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import org.lwjgl.sdl.SDL_Event;
import org.lwjgl.sdl.SDLScancode;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import net.minecraft.util.Util;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import dev.uns.client.PictureInPicture;

@Mixin(Minecraft.class)
abstract class PreviewLoopMixin {
    @Shadow private long lastActiveTime;

    // The temporary SDL window must not change the saved fullscreen preference.
    @Inject(method = "fullscreenStateChanged", at = @At("HEAD"), cancellable = true)
    private void uns$pipTemporaryWindow(CallbackInfo ci) {
        if (PictureInPicture.active()) ci.cancel();
    }

    @Inject(method = "runTick", at = @At("HEAD"))
    private void uns$pipUpdate(CallbackInfo ci) {
        PictureInPicture.update();
    }

    @Inject(method = "pauseIfInactive", at = @At("HEAD"), cancellable = true)
    private void uns$pipStayRunning(CallbackInfo ci) {
        if (PictureInPicture.active()) {
            lastActiveTime = Util.getMillis();
            ci.cancel();
        }
    }
}

@Mixin(SDLEventHandler.class)
abstract class PreviewEventsMixin {
    // RSM also intercepts F11 at HEAD. Only take precedence while our preview is enabled.
    @Inject(method = "handleKeyEvent", at = @At("HEAD"), cancellable = true, order = 900)
    private void uns$pipKey(SDL_Event event, CallbackInfo ci) {
        if (PictureInPicture.active()) {
            ci.cancel();
        } else if (event.key().scancode() == SDLScancode.SDL_SCANCODE_F11 && event.key().down() && PictureInPicture.enabled()
                && (event.key().repeat() || PictureInPicture.request())) {
            ci.cancel();
        }
    }

    @Inject(method = {"handleMouseMotionEvent", "handleMouseButtonEvent", "handleMouseWheelEvent",
            "handleTextInputEvent", "handleTextEditingEvent"}, at = @At("HEAD"), cancellable = true)
    private void uns$pipBlockInput(CallbackInfo ci) {
        if (PictureInPicture.active()) ci.cancel();
    }
}

@Mixin(InputConstants.class)
abstract class PreviewMouseMixin {
    @Inject(method = "grabMouse", at = @At("HEAD"), cancellable = true)
    private static void uns$pipAvoidGrabOnResize(CallbackInfo ci) {
        if (PictureInPicture.active()) ci.cancel();
    }
}

@Mixin(FramerateLimitTracker.class)
abstract class PreviewFpsMixin {
    @Inject(method = "getFramerateLimit", at = @At("RETURN"), cancellable = true)
    private void uns$pipLimit(CallbackInfoReturnable<Integer> cir) {
        if (PictureInPicture.active()) cir.setReturnValue(Math.min(30, cir.getReturnValueI()));
    }
}

@Mixin(Options.class)
abstract class PreviewGraphicsMixin {
    @Inject(method = "getEffectiveRenderDistance", at = @At("RETURN"), cancellable = true)
    private void uns$pipDistance(CallbackInfoReturnable<Integer> cir) {
        if (PictureInPicture.active()) cir.setReturnValue(Math.min(3, cir.getReturnValueI()));
    }

    @Inject(method = "getCloudStatus", at = @At("HEAD"), cancellable = true)
    private void uns$pipClouds(CallbackInfoReturnable<CloudStatus> cir) {
        if (PictureInPicture.active()) cir.setReturnValue(CloudStatus.OFF);
    }
}

@Mixin(Window.class)
abstract class PreviewWindowMixin {
    @ModifyArgs(method = "applyWindowed", at = @At(value = "INVOKE",
            target = "Lcom/mojang/blaze3d/platform/Window;setWindowSizeAndPosition(IIII)Z"))
    private void uns$pipPositionPreview(Args args) {
        if (PictureInPicture.switching() && PictureInPicture.active()) {
            args.set(0, PictureInPicture.left());
            args.set(1, PictureInPicture.top());
        }
    }

    // SDL_SyncWindow can block the render thread for 500 ms on X11.
    @Inject(method = "syncWindow", at = @At("HEAD"), cancellable = true)
    private void uns$pipAsyncResize(CallbackInfo ci) {
        if (PictureInPicture.switching()) ci.cancel();
    }
}
