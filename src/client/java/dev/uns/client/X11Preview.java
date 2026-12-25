package dev.uns.client;

import com.sun.jna.Library;
import com.sun.jna.Memory;
import com.sun.jna.Native;
import com.sun.jna.Pointer;
import static org.lwjgl.sdl.SDLProperties.*;
import static org.lwjgl.sdl.SDLVideo.*;

/** Separate XCB connection so SDL keeps its own event queue. */
final class X11Preview implements PreviewPlatform {
    private interface Xlib extends Library {
        int XDefaultRootWindow(Pointer display);
        byte XKeysymToKeycode(Pointer display, long keysym);
    }

    private interface Xcb extends Library {
        Pointer xcb_connect(String display, Pointer screen);
        int xcb_connection_has_error(Pointer connection);
        int xcb_grab_key_checked(Pointer c, byte owner, int root, short modifiers, byte key, byte pointerMode, byte keyboardMode);
        int xcb_set_input_focus_checked(Pointer c, byte revert, int window, int time);
        Pointer xcb_request_check(Pointer c, int cookie);
        Pointer xcb_poll_for_event(Pointer c);
        void xcb_disconnect(Pointer c);
    }

    private interface Shape extends Library {
        int xcb_shape_rectangles_checked(Pointer c, byte op, byte kind, byte ordering, int window,
                short x, short y, int count, Pointer rectangles);
        int xcb_shape_mask_checked(Pointer c, byte op, byte kind, int window, short x, short y, int mask);
    }

    private static final byte BOUNDING = 0, INPUT = 2, ASYNC = 1;
    private static final Xcb X = Native.load("xcb", Xcb.class);
    private static final Shape SHAPE = Native.load("xcb-shape", Shape.class);
    private final int window;
    private final byte f11;
    private final Pointer connection;
    private boolean shaped;

    X11Preview(long handle) {
        int props = SDL_GetWindowProperties(handle);
        window = (int) SDL_GetNumberProperty(props, SDL_PROP_WINDOW_X11_WINDOW_NUMBER, 0);
        long display = SDL_GetPointerProperty(props, SDL_PROP_WINDOW_X11_DISPLAY_POINTER, 0);
        if (window == 0 || display == 0) throw new IllegalStateException("This feature requires X11.");
        Xlib xlib = Native.load("X11", Xlib.class);
        int root = xlib.XDefaultRootWindow(new Pointer(display));
        f11 = xlib.XKeysymToKeycode(new Pointer(display), 0xffc8);
        if (f11 == 0) throw new IllegalStateException("F11 is unavailable.");
        connection = X.xcb_connect(null, null);
        try {
            checkConnection();
            // Plain F11, also with Caps Lock and/or Num Lock.
            for (int mods : new int[]{0, 2, 16, 18}) {
                if (!ok(X.xcb_grab_key_checked(connection, (byte)0, root, (short)mods, f11, ASYNC, ASYNC)))
                    throw new IllegalStateException("Another app is using F11.");
            }
        } catch (RuntimeException | LinkageError e) {
            X.xcb_disconnect(connection);
            throw e;
        }
    }

    private void checkConnection() {
        if (X.xcb_connection_has_error(connection) != 0) throw new IllegalStateException("Lost connection to X11.");
    }

    private boolean ok(int cookie) {
        return ok(connection, cookie);
    }

    private static boolean ok(Pointer connection, int cookie) {
        Pointer error = X.xcb_request_check(connection, cookie);
        if (error == null) return true;
        Native.free(Pointer.nativeValue(error));
        return false;
    }

    @Override public void shape(int width, int height, int radius) {
        try (Memory rows = new Memory(8L * height)) {
            for (int y = 0; y < height; y++) {
                double dy = Math.max(0, radius - Math.min(y, height - 1 - y) - 0.5);
                int inset = (int)Math.round(radius - Math.sqrt(radius * radius - dy * dy));
                rows.setShort(8L*y, (short)inset);
                rows.setShort(8L*y + 2, (short)y);
                rows.setShort(8L*y + 4, (short)(width - 2*inset));
                rows.setShort(8L*y + 6, (short)1);
            }
            shaped = true;
            if (!rectangles(BOUNDING, height, rows) || !rectangles(INPUT, 0, null))
                throw new IllegalStateException("The X11 Shape extension is unavailable.");
        }
        checkConnection();
    }

    private boolean rectangles(byte kind, int count, Pointer rows) {
        return ok(SHAPE.xcb_shape_rectangles_checked(connection, (byte)0, kind, (byte)0,
                window, (short)0, (short)0, count, rows));
    }

    @Override public boolean restoreRequested() {
        checkConnection();
        Pointer event;
        while ((event = X.xcb_poll_for_event(connection)) != null) {
            try {
                if (event.getByte(0) == 2 && event.getByte(1) == f11) return true;
            } finally {
                Native.free(Pointer.nativeValue(event));
            }
        }
        return false;
    }

    static void refocus(long handle) {
        int window = (int) SDL_GetNumberProperty(SDL_GetWindowProperties(handle), SDL_PROP_WINDOW_X11_WINDOW_NUMBER, 0);
        if (window == 0) return;
        Pointer c = X.xcb_connect(null, null);
        try {
            if (X.xcb_connection_has_error(c) == 0) {
                ok(c, X.xcb_set_input_focus_checked(c, (byte)1, window, 0));
            }
        } finally {
            X.xcb_disconnect(c);
        }
    }

    @Override public void focus() {
        ok(X.xcb_set_input_focus_checked(connection, (byte)1, window, 0));
    }

    @Override public void close() {
        try {
            if (shaped) {
                for (byte kind : new byte[]{INPUT, BOUNDING})
                    ok(SHAPE.xcb_shape_mask_checked(connection, (byte)0, kind, window, (short)0, (short)0, 0));
            }
        } finally {
            X.xcb_disconnect(connection);
        }
    }
}
