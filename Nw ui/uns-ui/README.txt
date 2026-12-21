Uns UI redesign - paste into src/main/java/dev/uns/client/ (overwrite when asked)

Replaced : UnsScreen.java, SmoothCanvas.java, HudEditorScreen.java
New      : Ui.java (design system / controls), WaypointStyle.java (waypoint settings reader)
Unchanged: DashboardTexture.java, HudLayout.java

New settings keys (stored through UnsClient.STATS): uiTheme, uiScale, uiAnimations, rememberPage,
waypointScale, waypointText, waypointOpacity, waypointDistance, waypointBeam, waypointFade.

Waypoints: call WaypointStyle.scale() / textScale() / alphaAt(distance) / showDistance() / showBeam()
from your waypoint renderer. The Settings controls only take effect once the renderer reads them.
