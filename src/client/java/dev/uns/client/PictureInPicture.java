package dev.uns.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.platform.Window;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import org.lwjgl.sdl.SDL_Rect;
import org.lwjgl.system.MemoryStack;
import static org.lwjgl.sdl.SDLVideo.*;
import static org.lwjgl.sdl.SDLMouse.SDL_SetWindowRelativeMouseMode;
import static org.lwjgl.sdl.SDLError.SDL_GetError;

public final class PictureInPicture {
    private static final int WIDTH = 427, HEIGHT = 240, GAP = 12;
    private static PictureInPicture current;
    private static boolean pending, interrupt, switching;
    private static int settleFrames;
    private static long checkFocusAt;
    private final PreviewPlatform platform;
    private final long handle;
    private final boolean fullscreen;
    private final long flags;
    private final int x, y, width, height, left, top;

    private PictureInPicture(Minecraft mc) {
        Window window = mc.getWindow();
        handle = window.handle();
        fullscreen = mc.options.fullscreen().get();
        flags = SDL_GetWindowFlags(handle);
        x = window.getX();
        y = window.getY();
        width = window.getScreenWidth();
        height = window.getScreenHeight();
        try (MemoryStack stack = MemoryStack.stackPush()) {
            SDL_Rect area = SDL_Rect.malloc(stack);
            check(SDL_GetDisplayUsableBounds(SDL_GetDisplayForWindow(handle), area));
            left = area.x() + area.w() - WIDTH - GAP;
            top = area.y() + GAP;
        }
        platform = PreviewPlatform.open(handle);
    }

    private static void check(boolean success) {
        if (!success) throw new IllegalStateException(SDL_GetError());
    }

    public static boolean active() { return current != null; }

    public static boolean switching() { return switching; }
    public static int left() { return current.left; }
    public static int top() { return current.top; }

    public static boolean enabled() {
        return UnsClient.STATS.flag("pictureInPicture", false);
    }

    static boolean settling() { return settleFrames > 0; }

    private static void brake() {
        // Catch-up ticks can run back-to-back without a camera frame between them.
        settleFrames = 2;
    }

    public static boolean request() {
        Minecraft mc = Minecraft.getInstance();
        if (!enabled() || mc.player == null || mc.gui.screen() != null || !mc.mouseHandler.isMouseGrabbed()) return false;
        pending = true;
        return true;
    }

    static void interrupt() {
        pending = false;
        if (active()) interrupt = true;
    }

    // Never switch video modes in the middle of a HUD render or SDL event dispatch.
    public static void update() {
        Minecraft mc = Minecraft.getInstance();
        if (settleFrames > 0) settleFrames--;
        if (current == null && !pending && checkFocusAt == 0) return;
        try {
            // X11 can remap the window after the first focus request.
            if (checkFocusAt != 0 && System.nanoTime() >= checkFocusAt) {
                checkFocusAt = 0;
                Window window = mc.getWindow();
                if (!active() && !window.isFocused()) {
                    SDL_RaiseWindow(window.handle());
                    PreviewPlatform.refocus(window.handle());
                    mc.mouseHandler.setIgnoreFirstMove();
                }
            }
            if (current != null) {
                boolean urgent = !enabled() || interrupt || mc.player == null || mc.gui.screen() != null
                        || !mc.mouseHandler.isMouseGrabbed();
                if (urgent || current.platform.restoreRequested()) current.restore(mc);
                else current.pin(mc.getWindow());
            } else if (pending) {
                pending = false;
                if (!enabled() || mc.player == null || mc.gui.screen() != null || !mc.mouseHandler.isMouseGrabbed()) return;
                checkFocusAt = 0;
                brake();
                current = new PictureInPicture(mc);
                current.enter(mc);
            }
        } catch (RuntimeException | LinkageError e) {
            if (current != null) {
                try {
                    current.restore(mc);
                } catch (RuntimeException | LinkageError restoreError) {
                    e.addSuppressed(restoreError);
                }
            }
            if (mc.player != null) mc.player.sendSystemMessage(ChatMessages.message("Picture in Picture: "
                    + (e instanceof IllegalStateException ? e.getMessage() : "Could not open the preview.")));
            org.slf4j.LoggerFactory.getLogger("Uns").warn("Picture in Picture failed", e);
        }
    }

    private void enter(Minecraft mc) {
        Window window = mc.getWindow();
        if ((SDL_GetWindowFlags(handle) & SDL_WINDOW_MAXIMIZED) != 0) check(SDL_RestoreWindow(handle));
        KeyMapping.releaseAll();
        check(SDL_SetWindowRelativeMouseMode(handle, false));
        check(SDL_SetWindowMouseGrab(handle, false));
        // Request the final floating size before leaving fullscreen.
        check(SDL_SetWindowBordered(handle, false));
        check(SDL_SetWindowAlwaysOnTop(handle, true));
        check(SDL_SetWindowSize(handle, WIDTH, HEIGHT));
        check(SDL_SetWindowPosition(handle, left, top));
        if (fullscreen) {
            switching = true;
            try {
                window.setWindowed(WIDTH, HEIGHT);
                mc.framebufferSizeChanged();
            } finally {
                switching = false;
            }
        }
        // SDL can replace native window styles while leaving fullscreen.
        platform.shape(WIDTH, HEIGHT, 16);
    }

    private void pin(Window window) {
        if (window.getX() != left || window.getY() != top) check(SDL_SetWindowPosition(handle, left, top));
        if (window.getScreenWidth() != WIDTH || window.getScreenHeight() != HEIGHT)
            check(SDL_SetWindowSize(handle, WIDTH, HEIGHT));
    }

    private void restore(Minecraft mc) {
        brake();
        current = null;
        interrupt = false;
        Window window = mc.getWindow();
        try (platform) {
            platform.beforeRestore();
            SDL_SetWindowAlwaysOnTop(handle, (flags & SDL_WINDOW_ALWAYS_ON_TOP) != 0);
            SDL_SetWindowBordered(handle, fullscreen || (flags & SDL_WINDOW_BORDERLESS) == 0);
            if (!fullscreen) {
                SDL_SetWindowSize(handle, width, height);
                SDL_SetWindowPosition(handle, x, y);
                if ((flags & SDL_WINDOW_MAXIMIZED) != 0) SDL_MaximizeWindow(handle);
            }
            window.setFullscreen(fullscreen);
            switching = true;
            try {
                window.updateFullscreenIfChanged();
            } finally {
                switching = false;
            }
            SDL_RaiseWindow(handle);
            platform.focus();
            checkFocusAt = System.nanoTime() + 120_000_000L;
        } finally {
            mc.mouseHandler.setIgnoreFirstMove();
            if (mc.player != null && mc.gui.screen() == null && mc.mouseHandler.isMouseGrabbed())
                InputConstants.grabMouse(window, window.getScreenWidth()/2.0, window.getScreenHeight()/2.0);
        }
    }
}
