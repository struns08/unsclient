# Separately licensed BetterPV profile viewer component

The nested `uns-profile-viewer` component retains BetterPV's original profile
viewer code, artwork, translations and third-party data from the user-provided
`BetterPV-master` 1.4.1 source. On 2026-12-29, the workspace owner confirmed they
have permission to copy and port BetterPV. This confirmation is the basis for
this integration; it does not grant general reuse rights to other recipients.
BetterPV-owned material remains All Rights Reserved, Copyright (c) Vyriv.
Its original license and third-party notices are bundled inside the nested JAR
under `META-INF/licenses/betterpv/` and included in the sources distribution.
The main project's GPL notice does not relicense this separate component.

Port changes resolve the upstream 26.3 version switches and RenderPearl/authlib
renames, add a module-toggle opener hook and `/uns pv` integration, and leave
standalone updater/announcement and in-world cosmetic initialization inactive.
The original 15-tab viewer UI and normal authenticated profile-service flow are
retained. No API access restrictions are removed. Live profile service access
depends on its availability and normal authorization.

`GlowingEnchants.java` reuses the bundled `EnchantTooltip.colorize` formatter,
its enchant maximum-level data and `PvDraw.chromaText` animation in normal item
tooltips. Presentation-only chat prefixes use the integration's `UnsChat`
helper for bold purple `[UNS]` branding; service client identifiers, authentication
protocol and diagnostic metadata remain unchanged.

Automatic loading-screen `/limbo`/fake-ban activation is disabled in this port.
The original `LoadingEggFinale`/`FakeBanScreen` implementation is now merged into
UNS's `LoadingTroll.java` under the same permission and retained BetterPV-owned
license. The explicit local `/ltr` command preserves its original sequence and
screen. Remote requests use a separately implemented, permission-gated visual
mode that does not issue commands or disconnect, and a WSS-only token transport.

# NoFrills Kuudra

The Etherwarp landing overlay and full-block raycast in `EtherwarpOverlay.java`
and `EtherwarpRaycastContext.java` additionally derive from the same GPL-3.0
NoFrills snapshot named below. `Viewmodel.java` and the `Viewmodel*` mixins
adapt that snapshot's complete Viewmodel settings and renderer/swing/equip behavior.
Minecraft 26.3 splits the original renderer across rendering and hand-state classes;
the full-swing restart threshold now uses the local player's `SwingState`.
Command Keybinds is an UNS key-to-command implementation. Mouse Lock
follows NoFrills' key-toggle/Garden/reset behavior
using UNS's existing mouse and keybinding hooks. Confirm Disconnect is UNS code
for manual pause-menu disconnects, distinct from NoFrills' network Disconnect Fix.

Rare-drop title layout takes behavioral inspiration from SkyHanni's
`SkyHanniItemTracker.handlePossibleRareDrop` and its item-name/value title.
UNS supplies its own renderer, NPC/Bazaar price selection, quantity aggregation
and display-mode handling; no SkyHanni title-manager code is bundled.

The Kuudra features in `dev.uns.client.kuudra` are adapted from
[NoFrills](https://github.com/WhatYouThing/NoFrills/tree/cf4c6d8ee3fb2c953d70cab9c1699d1c4d591079),
by WhatYouThing and contributors, under the GNU General Public License version 3.
The full license is included in `licenses/NoFrills-GPL-3.0.txt` and distributed
in `META-INF/licenses`. The complete adapted source is included in the UNS sources JAR.

The port retains the ten Kuudra feature classes, Kuudra phase/pre-spot logic,
market-ID normalization and shard metadata parsing. `KuudraCompat`,
`KuudraRuntime` and `KuudraTools` bind these to UNS configuration, native Fabric
events, Minecraft 26.3 gizmos, inventory hooks and movable HUDs. UNS reuses
SkyBlock API prices instead of contacting the NoFrills pricing service, offers
NPC pricing by default for Ironman, uses its existing chat prefix and gold money
text, scopes cached shard metadata per account, handles empty lore and clears
loot totals before recalculating changed containers. Boss health and Fresh Tools
HUD behavior follow NoFrills' `BossHealth` and `FreshToolsTimer` elements.
Kuudra pickup coordinates retain NoFrills' upstream attribution to Odin.

This release and its combined adapted work are distributed under GPL-3.0;
individual third-party files retain their existing notices and license terms.

# Skyblocker

Fishing hotspot detection consulted SkyOcean's `api/HotspotAPI.kt` and
`features/fishing/HotspotFeatures.kt` in the local `ebdab83` source snapshot as
behavioral references for label recognition and ring-particle observations.
`FishingHotspots.java` and `HotspotRules.java` are UNS implementations using
native circle gizmos, observed particle colors and a bounded sample tracker;
no SkyOcean rendering or event implementation is bundled.

The commission landmark coordinates and Slayer behavior in Uns are adapted from
Skyblocker, distributed under the GNU Lesser General Public License version 3.
The [Skyblocker source snapshot](https://github.com/struns08/unsclient/tree/ebdab83/SKYBLOCKER%20SRC/Skyblocker-main)
is available in the repository history.

Relevant upstream files include `MetalDetector.java`, `CrystalsChestHighlighter.java`, `MiningLocationLabel.java`, `CommissionLabels.java`,
`SlayerManager.java`, `SlayerType.java`, and the `skyblock/slayers` package.
The adaptations in `CommissionMarkers.java` and `Slayers.java` are provided in source
form. The upstream license is included in `licenses/Skyblocker-LGPL-3.0.txt`.

The Pickobulus preview in `MiningPreviewRules.java`, `MiningPreviewBlocks.java`
and `MiningAreaOverlays.java` adapts Skyblocker's `PickobulusHelper.java` from
the same snapshot, including the 8³ snapshot, 6³ ordered exposure simulation,
launch origin/range and regenerating, Crystal Hollows, Glacite Tunnels and
Mineshaft block behavior. Mining Spread's bounded candidate traversal is UNS
code; it is an estimate and does not reproduce a known server random selection.

`SweepOverlay.java` and `SweepPreviewRules.java` adapt Skyblocker's
`skyblock/foraging/SweepOverlay.java` from the same LGPL-3.0 snapshot, including
the Fig/Mangrove/Helix Sweep thresholds, 26-neighbor traversal, basic-wood cap
and log eligibility. UNS supplies its own configuration and rendering hooks,
bounded refresh cache and optional manually entered Sweep stat. The feature
previews normal chopping only; it does not throw axes or automate chopping.

The metal detector search in `MetalDetectorSearch.java` adapts Skyblocker's
`MetalDetector.java` from that snapshot, including its Keeper offsets and known
chest layout. UNS adds a three-dimensional no-Keeper distance-shell search,
recovery from contradictory samples and its own themed HUD/outline renderer.
SkyOcean's `features/mining/hollows/MetalDetectorSolver.kt` and SkyHanni's
`features/mining/crystalhollows/MetalDetectorSolver.kt` in the same repository
snapshot were behavioral references for manual reset, height guidance, loot
cooldown and chest guidance. No other mod is required to run this module.

The standalone Dungeons section adapts Skyblocker commit
[4df58c1](https://github.com/SkyblockerMod/Skyblocker/tree/4df58c1)
under the same license. Adapted code includes the dungeon puzzle and device
solvers, Blood Camp, terminal rules, score calculations and dungeon HUD logic.
The room data, Water Board solutions, Goldor markers and optional recolored
dungeon resource pack come from the same source. The implementation in
`dev.uns.client.dungeon` and `DungeonTerminals.java` uses Uns configuration,
client events and rendering.

The large Spirit Leap replacement in `DungeonMenus.java` and the alive-tab-order
map decoration association in `DungeonMap.java` also adapt the same snapshot's
`LeapOverlay.java` and `DungeonMap.java`. The original server container remains
open while Uns renders the map and teammate buttons.

Many room fingerprints and secret waypoints are derived from
[DungeonRoomsMod](https://github.com/Quantizr/DungeonRoomsMod), copyright
2021 Quantizr(_risk), GPL-3.0. See `assets/uns/dungeons/catacombs/attribution.md`
and `licenses/DungeonRoomsMod-GPL-3.0.txt`.

Fancy Bars adapts the status parsing, speed limits and rendering logic of
Skyblocker's `StatusBarTracker`, `FancyStatusBars` and `StatusBarType`. The
bar sprites including the vitality, speed and defense icons are distributed
under the same LGPL-3.0 license.

# Dungeon minimap

The early room lookup in `DungeonLayout.java` adapts the column format and
`room-cores.json` from [Odin for 26.3](https://github.com/odtheking/Odin/tree/925f086),
copyright 2025 odtheking. The BSD 3-Clause license is included in
`licenses/Odin-BSD-3-Clause.txt`. Room difficulty ratings, the legacy layout IDs in
`legacy-rooms.json` and map behavior follow
[IllegalMap](https://github.com/UnclaimedBloom6/IllegalMap), copyright 2024
UnclaimedBloom6. Its MIT license is included in `licenses/IllegalMap-MIT.txt`.
Both sources have been adapted to the Uns client.

# SkyHanni

The standalone Diana module adapts behavior from the local SkyHanni snapshot
in `SkyHanni-beta`, particularly `features/event/diana`, `config/features/event/diana`,
`PolynomialFitter.kt` and `LocationUtils.kt`. Its creature names, drop identifiers
and Hub warp positions are from the SkyHanni Studios repository
([Diana](https://github.com/SkyHanniStudios/SkyHanni-REPO/blob/main/constants/events/Diana.json),
[DianaDrops](https://github.com/SkyHanniStudios/SkyHanni-REPO/blob/main/constants/DianaDrops.json)
and [Warps](https://github.com/SkyHanniStudios/SkyHanni-REPO/blob/main/constants/Warps.json)).

Dungeons also uses SkyHanni 9.9.0 for Minecraft 26.3 and the local
`SkyHanni-beta` snapshot as behavioral references for dungeon events,
Secret Tracker, party listings, alerts, Croesus, the race guide and chat filters.
The Livid, race, dungeon item and skull data are adapted from
[SkyHanni-REPO](https://github.com/SkyHanniStudios/SkyHanni-REPO/tree/main/constants).
Its MIT license is included in `licenses/SkyHanni-REPO-MIT.txt`.

# Rescue Mission port

`RescueSolver.java` and `RescueRoutes.Progress` adapt the mission flow and
parkour rendering/progression in SkyHanni contributors' `RescueMissionWaypoints.kt`
and `ParkourHelper.kt`, from the local SkyHanni beta source snapshot (workspace
Git snapshot `ebdab83`). The navigation rendering is adapted for Minecraft 26.3's
native gizmos. SkyHanni's LGPL-2.1 license is included in
`licenses/SkyHanni-LGPL-2.1.txt`; upstream source is available at
https://github.com/SkyHanniStudios/SkyHanni/tree/beta . Modified source is shipped
in this release's sources JAR. The combined project continues to be distributed
under its existing GPL-3.0 terms.

`assets/uns/rescue-routes.json` and `assets/uns/rescue-crimson-graph.json` are
unmodified SkyHanni-REPO data from revision
`516d0cdeb50627f0b194cbe1dee3c9f14e4d4df3`, respectively
`constants/RescueMissionWaypoints.json` and
`constants/island_graphs/CRIMSON_ISLE.json`. Their MIT license is included in
`licenses/SkyHanni-REPO-MIT.txt`. This snapshot has no Mage S-rank Rescue route.

# Navigation port

`Navigation.java` and `NavigationGraph.java` adapt SkyHanni contributors'
`NavigationHelper.kt`, `IslandGraphs.kt`, `Graph.kt` and `GraphUtils.kt` from the
locally supplied source retained in workspace Git snapshot `ebdab83`.
They retain the destination tag filtering, distance-sorted and deduplicated search,
instant exact/single matches, coordinate goals, directed shortest paths and
same-name destination rerouting. Minecraft/Fabric integration and chat commands
are adapted to this project's existing 26.3 mappings and architecture.

`NavigationLineRenderer.java` extracts the existing Rescue Solver renderer, itself
adapted from SkyHanni's `PathRenderer.kt`, so both features share the same curved
near segment and six-pixel line styling. SkyHanni's LGPL-2.1 license is included
in `licenses/SkyHanni-LGPL-2.1.txt`; the modified source is shipped in the sources
JAR under the combined project's existing GPL-3.0 distribution terms.

The 20 unmodified graph files under `assets/uns/navigation` are from
`SkyHanniStudios/SkyHanni-REPO/constants/island_graphs` at revision
`516d0cdeb50627f0b194cbe1dee3c9f14e4d4df3`, the same revision already used for
Rescue Solver data. Their MIT license is included in
`licenses/SkyHanni-REPO-MIT.txt`. No graph downloads occur during gameplay.

# Lexend

[Lexend SemiBold](https://github.com/googlefonts/lexend) is distributed under
the SIL Open Font License 1.1. The license and copyright notice are included
in `META-INF/licenses/Lexend-OFL.txt`.

# Render Chest

Uns bundles [Render Chest](https://github.com/AzureAaron/RenderChest) by AzureAaron
under the Apache License 2.0. Its license is included in the nested library jar.

# NotEnoughUpdates item repository

The bundled item names, descriptions, recipe data, and sack membership index
(`assets/uns/sacks.properties`, based on `constants/sacks.json`) are derived from
[NotEnoughUpdates-REPO](https://github.com/NotEnoughUpdates/NotEnoughUpdates-REPO),
distributed under the MIT license. Its license is included in
`licenses/NEU-REPO-MIT.txt`. The local conversion script is
`tools/import-neu.mjs`. The browser uses the bundled snapshot and makes no
network requests.

# RedSandMacro

The route follower, waypoint markers, camera control, drill handling and X11
Picture in Picture window are adapted from RedSandMacro (RSM) for 26.3.
The CC0 1.0 Universal dedication is included in `licenses/RedSandMacro-CC0.txt`.
