# Navigation

The **General → Navigation** module adapts SkyHanni's navigation command to the existing Fabric 26.3 client.

- `/uns nav` or `/unsnav`: list reachable NPCs, areas and other supported destinations on the current island, sorted by shortest route distance.
- `/uns nav <name>`: search case-insensitively. An exact name or a single match starts immediately when Instant navigation is enabled.
- Click a result to begin following its route. Results are paginated; stale buttons from another island, profile or search are rejected.
- `/uns nav <x> <y> <z>`: route toward a coordinate goal. Decimal and relative `~` coordinates are supported.
- `/uns nav stop`: cancel. The start message also has Stop and Back to results buttons.

Routes recalculate off the client thread, at most twice per second while moving, and can select a nearer reachable copy of the same named destination. Named search excludes disconnected destinations rather than presenting them as zero-distance matches. Navigation automatically stops when you arrive, disable the module, change worlds, switch profiles or enter another mapped region.

The same `NavigationLineRenderer` is used by Rescue Solver and general navigation: a curved near-player segment followed by six-pixel world lines. Rescue's existing anchor and style are preserved. Navigation settings allow instant matching, starting the line at eye height, a destination box, distance/progress labels and route color; the default route color follows the client theme.

Chat Waypoints also uses this renderer for a direct guide line to each activated chat marker. **General → Chat Waypoints → Waypoint line** controls it and starts enabled. The line follows the existing waypoint color; disabling it leaves markers visible. Lines share the marker's 60-second lifetime and disappear when the marker is dismissed, cleared or removed on a world change. This direct connector does not start or replace a `/uns nav` route.

Twenty public SkyHanni-REPO island graphs are bundled at revision `516d0cdeb50627f0b194cbe1dee3c9f14e4d4df3`. Unsupported islands report that no map is available. Spider's Den, Farming Islands and Winter API names are translated to the matching repository file. Dwarven Mines selects the separate Glacite Tunnels graph for the same scoreboard areas as the original implementation.

Guidance follows the mapped network; it does not perform live voxel pathfinding, auto-walk, warp or click anything. The final link to a custom coordinate goal is an approximate connection from the nearest mapped node. Private islands, Gardens and procedural instances have no general-purpose map. No network requests happen during navigation.

Sources, licensing and graph attribution are recorded in `THIRD_PARTY_NOTICES.md`; adapted source is included in the release's sources JAR.
