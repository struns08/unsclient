# Mining previews — UNS 0.24.48

Two separate modules under **Visuals**:

- **Mining Spread Overlay** highlights connected blocks of the same resource as
  the targeted block. It shows a pool of possible targets, not the server's random
  selections or a guaranteed number of extra blocks. Configurable depth 1–4,
  render cap 16–128, color, fill and opacity. Default: depth 2, cap 64,
  teal outlines with a tinted aimed block. No floating Mining Spread text label.
  Gemstones are excluded because they use Gemstone Spread.
- **Pickobulus Area** uses Skyblocker's `PickobulusHelper` simulation, including
  its 20-block ray from eye height + 0.53625, 8³ block snapshot, ordered 6³ inner
  scan and progressive exposure when blocks are removed. The Dwarven Mines,
  Gold Mines/Deep Caverns, Crystal Hollows, Glacite Tunnels/Lake and Mineshafts
  use the corresponding upstream rules. Configurable color, fill, opacity,
  label and whether to preview during cooldown. Default: cyan outlines.
  Both previews tint the aimed block by default; this can be disabled separately
  from the surrounding blocks' optional fill.

Both start disabled, require a mining tool and operate only on already loaded
blocks. Outlines respect depth. They do not mine, send clicks, modify the world
or send commands. Opening a menu, changing world or disabling a module clears or
hides its preview. Calculations happen on client ticks at most every 100ms for
a stable target, outside rendering; spread redraws immediately on a new target.

Mining Spread mechanics reference:
[Mining Spread](https://hypixelskyblock.minecraft.wiki/w/Mining_Spread).
Candidate blocks are six-neighbor connected, cannot jump through air or another
resource, and exclude positions below the player's feet while not looking down.
The configured depth/cap are preview limits, not character stat settings. The
preview does not model server tie-breaking, random chance, conditional spread
bonuses or prioritization of partially mined blocks.

Pickobulus source:
`ebdab83:SKYBLOCKER SRC/Skyblocker-main/src/main/java/de/hysky/skyblocker/skyblock/dwarven/PickobulusHelper.java`.
It is adapted under LGPL-3.0 with the license/attribution included in the release.
Protected regions, server changes, special block variants and latency can still
make the live result differ from the preview.

Verification: `gradle -I scripts/verify-mining-previews.init.gradle verifyMiningPreviews --offline`.
The checks cover scan bounds, scan-order exposure, regenerating vs removed
blocks, connected candidate traversal, caps, foot filtering and resource rules.
Live appearance and Hypixel ability results still need an in-game check.
