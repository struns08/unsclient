# NoFrills Kuudra port — UNS 0.24.44

Enable **Modules → Combat → Kuudra**, open its settings, and enable the individual
features you want. Both the master module and individual features start disabled,
matching NoFrills' opt-in behavior. No companion mod is required.

## Included features

| NoFrills feature | UNS behavior |
| --- | --- |
| Kuudra hitbox | Yellow outline on the size-30, 100,000-base-health Magma Cube. Configurable color; respects depth as upstream does. |
| Supply beacons | Cyan 256-block beams at supply crates, using the upstream giant-hand texture hash and position/yaw offset, during collection. |
| Drop-off beacons | Yellow beams at `BRING SUPPLY CHEST HERE` markers; removed when the marker changes. |
| Build pile beacons | Red beams on unbuilt `PROGRESS: …%` piles. |
| Announce missing | After 20 server ticks in collection, announce the missing pre or secondary supply using the upstream spot coordinates. |
| Crate priority | The same seven missing-supply messages and four pre-position routing tables as NoFrills. Responds only to server-formatted party messages. |
| Fresh Tools announcement | Optional configurable message, default `/pc FRESH!`, on the exact game activation message. |
| Fresh Tools HUD | A separate movable, server-tick-based 10-second timer. |
| Kuudra health HUD | Normal DPS health/percentage and Infernal's 240-million-health conversion, with optional team DPS. |
| Shop cleaner | Hides and blocks the same irrelevant perk-shop entries. Does not mutate server inventory stacks. |
| Loot chest value | Contents minus key cost, with faction resources, reputation/accessory discounts, pet essence bonus, shard essence bonuses and optional salvage valuation. |
| Vesuvius helper | Opened/unopened/rerolled run colors, tier labels, best chest highlight, configurable high-profit threshold and value tooltips. |

Fresh Tools and Kuudra Health have their own entries in the HUD editor. Backgrounds
can be enabled and use the same Light, Dark or Clear Glass design settings as the
other UNS HUDs. They are plain text by default, as in NoFrills.

NPC pricing is the default for Ironman. Enable **Bazaar / auction values** for
market valuation. Values depend on available synced quotes. Choose your faction,
reputation, discount accessory and pet essence bonus in settings. Attribute Menu
data is cached per Minecraft account for Lava Leech, Komodo Dragon and Tiamat
bonuses, following NoFrills' Attribute Menu parsing.

## Source and adaptations

Source: [WhatYouThing/NoFrills, cf4c6d8](https://github.com/WhatYouThing/NoFrills/tree/cf4c6d8ee3fb2c953d70cab9c1699d1c4d591079).
GPL-3.0 license and attribution are packaged with the release and full source.

The supplied `nofrills-master` directory contains an unrelated TypeScript utility
monorepo, so it was left untouched. The public Minecraft NoFrills repository was
used instead. Its current Kuudra directory has ten feature classes. The README's
older Drain/Stun entries are absent from that current source and are not claimed
as included in this port.

UNS replaces the event/config/rendering framework and remote pricing service,
preserves the feature decisions, and extracts phase/health/supply rules into
`KuudraRules` for direct tests. Fixes include safe empty lore, per-screen state,
full loot-total recomputation, dye highlights attached to the correct chest,
correct gold money text, account-specific shard caching, and no stale HUD after
the run-end tokens message. Features reset on world changes and module disable.

The original UI files were copied under `backups/pre-kuudra-0.24.43` before editing.

## Verification

Run `gradle -I scripts/verify-kuudra.init.gradle verifyKuudra --offline` to verify
phase matching, all 28 crate-priority cases (including compact/case variants),
missing-primary/secondary supply behavior, Infernal health conversion, salvage
star costs and the critical event hooks. Build with the bundled Java 25/Gradle 9.6.

The automated checks do not connect to Hypixel. Entity timing, beam placement,
server chat/localization and live reward menus still require an in-game Kuudra
run; a successful build does not establish perfect live behavior.
