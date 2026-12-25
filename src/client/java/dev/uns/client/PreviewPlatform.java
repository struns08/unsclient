package dev.uns.client;

import static org.lwjgl.sdl.SDLVideo.SDL_GetCurrentVideoDriver;

/** Load only the native bindings for the video driver SDL is actually using. */
interface PreviewPlatform extends AutoCloseable {
    static PreviewPlatform open(long handle) {
        String driver = SDL_GetCurrentVideoDriver();
        if ("windows".equals(driver)) return new WindowsPreview(handle);
        if ("x11".equals(driver)) return new X11Preview(handle);
        throw new IllegalStateException("Picture in Picture requires Windows or X11.");
    }

    static void refocus(long handle) {
        if ("windows".equals(SDL_GetCurrentVideoDriver())) WindowsPreview.refocus(handle);
        else X11Preview.refocus(handle);
    }

    void shape(int width, int height, int radius);
    boolean restoreRequested();
    default void beforeRestore() {}
    void focus();
    @Override void close();
}
