# Sweep Overlay

Available in `/uns` → Modules → Visuals. Disabled on first launch.

Hold an axe and aim at a log to preview connected logs up to your Sweep limit.
The overlay supports the Hub, Park, private island, Galatea and Torrhus Canyon.
Galatea uses Fig/Mangrove thresholds; Torrhus uses Helix thresholds and keeps
the two wood colors separate. Basic trees have a 36-log cap. These rules and
the 26-neighbor traversal are adapted from Skyblocker (see third-party notices).

Automatic mode reads Sweep from the player list every half-second. Enable its
stat entry with `/tablist`. If unavailable, use the optional manual Sweep stat
setting. The overlay does not assume a stat when the entry is missing.

Configuration includes outline color, fill, fill opacity and aimed-block tint.
The connected-block search is bounded and refreshed at most every 100 ms while
aim remains on the same target. Switching targets updates immediately. The
overlay clears on menus, tool changes, world changes and unsupported locations.

This previews normal chopping, not thrown-axe trajectories. Server selections
may differ; the module never mines blocks or sends an ability activation.
