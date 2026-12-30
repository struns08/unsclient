# Drop cards and hotspot default — 0.24.59

Rare-drop notification cards now use the same time-based soft pop, movement and
fade as drop titles. The cached card background fades too, rather than appearing
fully opaque before the text. The feature starts enabled independently of the
menu-animation setting, with an **Animate drop notifications** toggle in Rare Drop
Alerts when Notification card mode is selected.

The entrance starts when a queued rare-drop card can first be shown, after closing
an inventory. Repeated items update one card's count and refresh its lifetime
without restarting its entrance. The settings preview plays the entrance; HUD
editor previews remain static for positioning. Other notification categories keep
their existing behavior.

Fishing hotspot fill now defaults to **80% opacity** in the renderer and settings,
and resetting Fishing configuration restores 80%. Explicitly saved custom opacity
values are retained.
