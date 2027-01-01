# Dungeon map and starts-with terminals — 0.24.86

## Map continuity

The map and attached dungeon info now remain visible through chat, player inventory
and ordinary chest/terminal menus. Full-screen mod pages still hide the normal HUD;
the large Spirit Leap replacement supplies its own map and avoids duplicating it.
The existing Hide in boss and End map preferences remain unchanged.

Confirmed runs are no longer cleared by API-only OTHER/DUNGEON_HUB island flickers.
Dungeon sidebar evidence takes precedence. Soft exits need a real hub/outside-area
sidebar signal; disconnects, world/profile transfers and disabling the modules still
reset the map normally.

Boss/completion API flags are armed independently after each run reset. An old true
flag from the previous world cannot immediately stop scanning, mark the new run
complete or hide its map. Genuine boss/end chat messages remain immediate. Ordinary
"You were defeated by ..." and ghost messages do not count as a run summary.

## Starts-with terminal

Written books glow naturally. Native glint is not proof that such an item was already
selected. The starts-with solver now includes matching written books and other
intrinsically glowing book/apple items. Actual correct clicks are remembered for
that menu, matching the supplied Skyblocker solver's selection flow. Normal items
that acquire glint after selection remain excluded. Letter matching strips formatting
and leading whitespace and is case-insensitive. Color/order/pane rules are preserved.

## Verification

Focused checks exercise long island-data flickers, world/profile boundaries, stale
boss/completion snapshots, real end summaries, ordinary deaths and written-book
selection. Compiled-call checks verify the real runtime handlers use these rules.
The Gradle build checks the existing Fabric/Minecraft versions. No live Hypixel test
has been performed.
