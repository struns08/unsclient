package dev.uns.client;

import com.sun.jna.Pointer;
import com.sun.jna.platform.win32.GDI32;
import com.sun.jna.platform.win32.Kernel32;
import com.sun.jna.platform.win32.User32;
import com.sun.jna.platform.win32.WinDef.HWND;
import com.sun.jna.platform.win32.WinDef.RECT;
import com.sun.jna.platform.win32.WinUser.MSG;
import java.util.concurrent.CompletableFuture;

import static com.sun.jna.platform.win32.WinUser.*;
import static org.lwjgl.sdl.SDLProperties.SDL_GetPointerProperty;
import static org.lwjgl.sdl.SDLVideo.SDL_GetWindowProperties;
import static org.lwjgl.sdl.SDLVideo.SDL_PROP_WINDOW_WIN32_HWND_POINTER;

/** Temporary pass-through window. No Win32 classes are initialized on X11. */
final class WindowsPreview implements PreviewPlatform {
    private static final int F11 = 0x7A, HOTKEY_ID = 1, WS_EX_NOACTIVATE = 0x08000000;
    private static final int PREVIEW_STYLE = WS_EX_LAYERED | WS_EX_TRANSPARENT | WS_EX_NOACTIVATE;
    private final HWND window;
    private final User32 user;
    private final Thread listener;
    private final int listenerId;
    private volatile boolean restore;
    private int addedStyle;
    private boolean shaped;

    WindowsPreview(long handle) {
        this(windowOf(handle), User32.INSTANCE, Kernel32.INSTANCE);
    }

    WindowsPreview(HWND window, User32 user, Kernel32 kernel) {
        this.window = window;
        this.user = user;
        // SDL drains the render thread's message queue. Give F11 its own queue
        // so the preview can always be closed while another app has focus.
        var ready = new CompletableFuture<Integer>();
        listener = Thread.ofPlatform().daemon().name("Uns PiP F11").start(() -> listen(ready, kernel));
        listenerId = ready.join();
        if (listenerId == 0) throw new IllegalStateException("Another app is using F11.");
    }

    private static HWND windowOf(long handle) {
        long hwnd = SDL_GetPointerProperty(SDL_GetWindowProperties(handle), SDL_PROP_WINDOW_WIN32_HWND_POINTER, 0);
        if (hwnd == 0) throw new IllegalStateException("Minecraft's window is unavailable.");
        return new HWND(new Pointer(hwnd));
    }

    private void listen(CompletableFuture<Integer> ready, Kernel32 kernel) {
        boolean registered = false;
        try {
            MSG message = new MSG();
            int threadId = kernel.GetCurrentThreadId();
            // Create a message queue before signaling readiness, even if we close immediately.
            user.PeekMessage(message, null, 0, 0, 0);
            registered = user.RegisterHotKey(null, HOTKEY_ID, MOD_NOREPEAT, F11);
            ready.complete(registered ? threadId : 0);
            if (!registered) return;
            while (user.GetMessage(message, null, WM_HOTKEY, WM_HOTKEY) > 0) {
                if (message.message == WM_HOTKEY && message.wParam.intValue() == HOTKEY_ID) break;
            }
        } catch (RuntimeException | LinkageError e) {
            if (!ready.completeExceptionally(e))
                org.slf4j.LoggerFactory.getLogger("Uns").warn("Picture in Picture hotkey failed", e);
        } finally {
            restore = true;
            if (registered) user.UnregisterHotKey(null, HOTKEY_ID);
        }
    }

    @Override public void shape(int width, int height, int radius) {
        int style = user.GetWindowLong(window, GWL_EXSTYLE);
        addedStyle = PREVIEW_STYLE & ~style;
        user.SetWindowLong(window, GWL_EXSTYLE, style | PREVIEW_STYLE);
        if ((user.GetWindowLong(window, GWL_EXSTYLE) & PREVIEW_STYLE) != PREVIEW_STYLE
                || ((addedStyle & WS_EX_LAYERED) != 0 && !user.SetLayeredWindowAttributes(window, 0, (byte)255, LWA_ALPHA))) {
            throw new IllegalStateException("Windows could not enable click-through.");
        }

        // Window regions use device pixels, including on high-DPI monitors.
        RECT bounds = new RECT();
        if (!user.GetWindowRect(window, bounds)) return;
        int w = bounds.right - bounds.left, h = bounds.bottom - bounds.top;
        if (w <= 0 || h <= 0) return;
        int diameter = Math.round(2f * radius * w / width);
        var region = GDI32.INSTANCE.CreateRoundRectRgn(0, 0, w + 1, h + 1, diameter, diameter);
        if (region != null) {
            shaped = user.SetWindowRgn(window, region, true) != 0;
            if (!shaped) GDI32.INSTANCE.DeleteObject(region);
        }
    }

    @Override public boolean restoreRequested() { return restore; }

    @Override public void beforeRestore() {
        if (shaped) {
            user.SetWindowRgn(window, null, true);
            shaped = false;
        }
        if (addedStyle != 0) {
            int style = user.GetWindowLong(window, GWL_EXSTYLE);
            user.SetWindowLong(window, GWL_EXSTYLE, style & ~addedStyle);
            addedStyle = 0;
        }
    }

    @Override public void focus() { user.SetForegroundWindow(window); }

    static void refocus(long handle) { User32.INSTANCE.SetForegroundWindow(windowOf(handle)); }

    @Override public void close() {
        if (!restore && listener.isAlive()) user.PostThreadMessage(listenerId, WM_QUIT, null, null);
    }
}
