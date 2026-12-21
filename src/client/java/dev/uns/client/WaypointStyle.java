package dev.uns.client;

/**
 * Waypoint appearance chosen on the Settings page. Call these from the waypoint renderer:
 * multiply marker geometry by {@link #scale()}, label text by {@link #textScale()}, the final
 * alpha by {@link #opacity()}, and skip the distance label or beam when the matching switch is off.
 */
public final class WaypointStyle {
    private WaypointStyle() {}
    /** Marker size multiplier, 0.50 to 1.50. Defaults to 0.70 so markers stay unobtrusive. */
    public static float scale() { return (50+5*UnsClient.STATS.option("waypointScale",4,21))/100f; }
    /** Label text multiplier, 0.50 to 1.50. Defaults to 0.75. */
    public static float textScale() { return (50+5*UnsClient.STATS.option("waypointText",5,21))/100f; }
    /** Overall alpha multiplier, 0.20 to 1.00. Defaults to 0.80. */
    public static float opacity() { return (20+5*UnsClient.STATS.option("waypointOpacity",12,17))/100f; }
    public static boolean showDistance() { return UnsClient.STATS.flag("waypointDistance",true); }
    public static boolean showBeam() { return UnsClient.STATS.flag("waypointBeam",true); }
    public static boolean showBox() { return UnsClient.STATS.flag("waypointBox",true); }
    /** When true, markers become more transparent as the player gets close. */
    public static boolean fadeNear() { return UnsClient.STATS.flag("waypointFade",true); }
    /** Alpha multiplier for a marker at the given distance in blocks, honouring {@link #fadeNear()}. */
    public static float alphaAt(double distance) {
        float base=opacity();
        if(!fadeNear()) return base;
        return base*(float)Math.max(.25,Math.min(1,(distance-2)/10));
    }
}
