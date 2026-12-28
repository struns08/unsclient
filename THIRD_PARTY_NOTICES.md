# NoFrills Kuudra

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
