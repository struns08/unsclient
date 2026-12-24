# Skyblocker

The commission landmark coordinates and Slayer behavior in Uns are adapted from
Skyblocker, distributed under the GNU Lesser General Public License version 3.
Upstream source is in `SKYBLOCKER SRC/Skyblocker-main` in this workspace.

Relevant upstream files include `MetalDetector.java`, `CrystalsChestHighlighter.java`, `MiningLocationLabel.java`, `CommissionLabels.java`,
`SlayerManager.java`, `SlayerType.java`, and the `skyblock/slayers` package.
The adaptations in `CommissionMarkers.java` and `Slayers.java` are provided in source
form. The upstream license is included in `licenses/Skyblocker-LGPL-3.0.txt`.

The visual terminal hints in `DungeonTerminals.java` adapt rules from Skyblocker's
`skyblock/dungeon/terminal` package under the same license. The Dungeons module
uses the installed Skyblocker mod for its original world solvers and secret waypoints.

# NotEnoughUpdates item repository

The bundled item names, descriptions, recipe data, and sack membership index
(`assets/uns/sacks.properties`, based on `constants/sacks.json`) are derived from
[NotEnoughUpdates-REPO](https://github.com/NotEnoughUpdates/NotEnoughUpdates-REPO),
distributed under the MIT license. Its license is included in
`licenses/NEU-REPO-MIT.txt`. The local conversion script is
`tools/import-neu.mjs`. The browser uses the bundled snapshot and makes no
network requests.
