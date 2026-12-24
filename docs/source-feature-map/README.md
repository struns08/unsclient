# Workspace feature map

This maps the local source snapshots in `E:/SKYBLOCK`. Start with [the searchable catalogue](catalogue.html): search by feature, item, class, configuration label, command, category or project. It works locally without a server or downloads. There are also per-project Markdown indexes with source links.

The catalogue reads all 4,626 Java, Kotlin and JavaScript source files across the ten trees below, plus the English SkyOcean and Skyblocker configuration translations. It indexes feature components, configuration labels/fields, module names and command literals. **Those entries are not a count of distinct features.** Supporting APIs, renderers, data classes, tests and build helpers have their own source records. Configurations often expose several controls for one feature.

This is a source inventory and feature-family map, not an in-game test or a claim that every component is enabled, finished or compatible with UNS. I inspected representative configuration, initialization and implementation files to interpret the families below; I have not individually audited every method. Local READMEs can describe older versions. Generated builds, caches, backups, dependencies packaged as JARs, binaries and downloaded assets are excluded from the source totals.

## Sources

| Source | Source files read | Lines | What it contains |
|---|---:|---:|---|
| [SkyHanni](SkyHanni.md) | 2,509 | 252,518 | Broad collection of SkyBlock helpers, trackers, overlays and configuration |
| [Skyblocker](Skyblocker.md) | 1,390 | 132,095 | Fabric SkyBlock helpers, dungeon/mining solvers, overlays and item interfaces |
| [SkyOcean](SkyOcean.md) | 516 | 39,423 | Item/storage tracking, crafting, inventory, mining, fishing, chat and cosmetics |
| [LEGIT](LEGIT.md) | 44 | 2,997 | Fishing/mining automation, camera, path/waypoint and HUD code |
| [IHAUNAT](IHAUNAT.md) | 19 | 995 | Small farming/auto-attack/camera/highlight prototype with example menu controls |
| [UNS](UNS.md) | 97 | 12,736 | Current working client |
| [UNS Updater](UNS-Updater.md) | 2 | 640 | Separate release checker and installer |
| [Discord relay](Discord-relay.md) | 2 | 320 | Retained Node relay and invite utility |
| [UI experiment](UI-experiment.md) | 42 | 4,195 | Older alternate UNS client/UI tree |
| [UI design reference](UI-design-reference.md) | 5 | 2,273 | Replacement menu, drawing, HUD-editor and waypoint-style reference files |

## SkyOcean

| Area | Feature families present |
|---|---|
| Storage and item search | Search tracked items; filter sources and sort results; item highlighting; search screens; location/source tracking |
| Tracked sources | Inventory, sacks, Sack of Sacks, backpacks/Ender Chest storage, wardrobe, accessory bag, island chests, vault, museum, Rift, forge, hunting box, farming/Galatea sources and drill/rod upgrades |
| Crafting and recipes | Crafting/forge recipe screens; crafting/forge/shop/Kat visitors; custom recipes; ingredient tree/raw views; multi-recipe craft helper and manager; owned-material evaluation; recipe modifiers and resource cutoffs |
| Sack interfaces | Sack value, sack HUD, HUD edit screen and sack chat notifications |
| Inventory | Salvaging helper, minion helper, inventory buttons and their editor, accessory helper and sorting, museum donation helper |
| Tooltips | Drill lore cleanup, dye hex, dungeon quality, Compact bars, Armadillo walked blocks, museum donation information, Midas paid breakdown, pet candy and storage previews |
| Item appearance | Rarity outlines; custom item models, skins, colors and states; item selection/customization UI; item stars and mob icons |
| Mining | Commission highlighting, Fetchur, Puzzler, forge reminders, HOTM stack/progress/cost/reminder features, metal detector, Crystal Hollows area walls and red carpets |
| Glacite and Scatha | Mineshaft announcements, corpse waypoints/key announcements, pity messages, worm/Scatha tracking |
| Fishing | Bobber timer, warning scaling, trophy-fish numbers, hotspots, wormholes and lava replacement |
| Garden | Pest warning, desk pest highlight, pest bait handling, Crop Fever effects and coin-rain overlay |
| Foraging | HOTF helper; Galatea Moonglade beacon and sound suppression helpers |
| Slayer | Boss, miniboss and Blaze slayer highlighting |
| Chat | Sack notifications, profiles in chat, bridge formatter, styled prefixes, white non messages, Piggy Bank repair helper, Blazetekk hiding and Markdown chat |
| Hotkeys | Conditional hotkeys, category/editor/presets UI, commands; island, plot, dungeon, mayor and logical conditions |
| Text editing | Text replacement rules, categories, manager and editor/modals |
| World/misc | Weather UI and alerts, previous servers, queue estimate, chest tracker, calendar minister, anvil helper, invulnerability animation, Implosion hiding and rat hitboxes |
| Fun | Player-animal transformations/modifiers, Timber, MaMow overlay; dungeon/Vanguard/slot-machine presentation features |

Recipe and item-search internals are concentrated in `features/recipe`, `features/item/search` and `features/item/sources`. Related helper/visitor/resolver files implement parts of a feature, rather than being separate modules.

## Skyblocker

| Area | Feature families present |
|---|---|
| Mining | Fetchur/Puzzler, metal detector, wishing compass, commission/crystal/nucleus waypoints and HUDs, drill fuel, Pickobulus helpers, commission highlighting and signal redial helpers |
| Crystal Hollows and Glacite | Crystal chest highlighting; location management; Glacite cold overlay; corpse and powder-mining profit trackers; fossil excavation calculations/solver and fossil-related helpers |
| Dungeons | Dungeon manager/map and secret waypoints/sync; secret tracking; terminal solvers/HUD; puzzle helpers; rare-room alerts; salvage/sellable-item highlighting; party helpers |
| Slayers | Slayer tracking and boss-specific helpers; consult the slayers subtree and combat configuration for exact controls |
| End/entity | End-specific helpers and entity highlighting/render features |
| Items | Item helpers, item list, search overlay, storage overlay, item protection/locking-related functionality and item information |
| Economy | Auction and Bazaar interfaces, calculators, museum helpers |
| HUD and navigation | Tab HUDs, fancy status bars, waypoints, quick navigation, shortcuts, radial menu, speed presets and teleport helpers |
| Profiles | Profile viewer and a second profile-viewer implementation tree |
| Other SkyBlock activities | Fishing, Garden, foraging, hunting, barn, accessories, Crimson Isle, Rift, experiments, Chocolate Factory, Carnival, events and mayors |
| Chat | Chat helpers and related formatting/filter/configuration |

Complete top-level gameplay families: `accessories`, `auction`, `barn`, `bazaar`, `calculators`, `carnival`, `chat`, `chocolatefactory`, `crimson`, `dungeon`, `dwarven`, `end`, `entity`, `events`, `experiment`, `fancybars`, `fishing`, `foraging`, `garden`, `hunting`, `item`, `itemlist`, `mayors`, `museum`, `profileviewer`, `profileviewer2`, `quicknav`, `radialMenu`, `rift`, `searchoverlay`, `shortcut`, `slayers`, `special`, `speedpreset`, `storageoverlay`, `tabhud`, `teleport`, `waypoint`.

The per-project index includes each source component and configuration field; the English translated settings carry many of the readable option descriptions. Deprecated configuration fields can still occur in that index and are not evidence that the old setting remains active.

## SkyHanni

| Area | Feature families/examples present |
|---|---|
| Garden | Crop milestones, time estimates, farming fortune, accessory checks, optimal speed/angle, Garden level, Jacob contest information, Anita medal profit, visitors, pests and Garden commands |
| Fishing | Barn/bobber timers, bait display/warnings, hook display, hotspot radar, lava replacement, creature visibility and mob-health displays |
| Mining | Mining events, gemstone money/hour, Crystal Nucleus tracking/profit, metal detector, high-heat warnings, nucleus barriers, fossil excavation solver/profit/scrap helpers |
| Mineshafts | Detection, waypoints, cave-in timer and profit per corpse |
| Slayer | Remaining kills, spawn-soon warnings, miniboss helpers, time messages, RNG meter, item profit, ground drops, mob/particle visibility; separate Zombie/Spider/Wolf/Enderman/Blaze/Vampire settings |
| Pets | Current pet display, XP tooltips, pet item/candy display, selected-pet highlighting, pet nametags and George helper |
| Dungeons | Blood timer, Croesus chest tracker, dungeon creation cooldown, death counter, party/finder helpers, chat/end cleanup, boss messages, Architect helpers and Dungeon Copilot |
| Inventory/economy | Better containers, chest value, auction outbid/highlight features, compactor sack-withdraw keybind, cookie/bit information, shop helpers, Fann costs and evolving items |
| Events | Diana burrows/profit helpers, Carnival goals/reminders/quick-start/fruit-digging/zombie-shootout, plus event-specific subtrees and settings |
| Crimson Isle | Ashfang helpers, miniboss respawn timers, Matriarch/Pablo/Sirih/Avorius helpers, rescue waypoints, Vanquisher sharing, volcano information and Sulphur Skitter highlighting |
| Rift | Living Metal and snake helpers, button/cap/berberis helpers, mob highlighting, tentacle waypoints and kill-zone warnings |
| Hunting | Fusion display/keybinds, hunting profit, shard tracking, lasso display, critter/capsule visibility and creature finders/highlighters |
| Progress | Skill bars/ETA/overflow/goals, achievement helpers, Bingo, Fame, gifting, minions and Stranded |
| General visuals/utilities | Chat helpers, commands, cosmetics/chroma, GUI features, item abilities, anvil helpers, summons and miscellaneous utilities |

Complete top-level feature families: `achievements`, `anvil`, `bingo`, `chat`, `chroma`, `combat`, `commands`, `cosmetics`, `dungeon`, `event`, `fame`, `fishing`, `foraging`, `garden`, `gifting`, `gui`, `hunting`, `inventory`, `itemabilities`, `mining`, `minion`, `misc`, `nether`, `pets`, `rift`, `skillprogress`, `slayer`, `stranded`, `summonings`.

SkyHanni has the largest configuration catalogue here. Its per-project index retains individual option names and simple literal descriptions, not just the headline families above. Some annotation descriptions use expressions or concatenated strings; the catalogue captures literal portions, and the linked source contains the complete wording.

## LEGIT

- Fishing controller: sound-triggered fishing automation and session catch state; fishing HUD. In this snapshot its detection explicitly checks XP-orb pickup sound.
- Mining controller: Red Sand/End Stone script states, ability-use and refuel states, rotation/path controls, optional pet swap and strafing settings.
- Waypoints: create/add/delete/select/list commands, waypoint lists and path selection.
- Camera/freelook controls and supporting keyboard/mouse/camera hooks.
- Inventory HUD, notification manager, world-change detection, Garden tab/container/slot scanners and player scanning utilities.
- Garden controller source is present; inspect its implementation before treating it as a finished farming feature.
- The GUI lists Fishing, Mining, Garden and QoL, alongside theme/example controls. Several GUI callbacks are empty, so visible menu labels should not be mistaken for fully wired settings.

## IHAUNAT

- Hold-key auto-attack controller, registered in the client tick handler.
- Farming path construction and movement state, including a Wheat/Carrot/Potato activation path; additional crop states appear in its enum. Enum values alone do not establish completed crop support.
- Freelook/camera controls and related mixins.
- Block highlighting controller/rendering and ESP helper source.
- The menu has General/Garden sections but still uses **Example module** and **Example setting** buttons. This is a prototype rather than a mature configurable feature suite.

## UNS and companion trees

The current UNS module names/descriptions are indexed directly from `UnsScreen.java`; implementation classes are indexed separately. The source currently includes:

- Playtime/location tracking, commissions/emissaries, Fetchur/Puzzler, commission/powder HUDs and Crystal Hollows minimap.
- Experimentation, metal detector and treasure-chest helpers; HUD editor, themes/fonts and light/dark/glass HUD styles.
- Health/mana, particles, item rarity, entity glow, hide-player/fire/XP-orb controls and freelook.
- Slayer Assist, pet display, fishing timer, Quick Fish and configurable profit tracking.
- Ability-ready/cooldown, drill-fuel, commission, drop, event, forge and Fire Sale alerts.
- Sacks notifications/value/search, storage previews, Item Search/ME Terminal, recipe trees/crafting views, Crafting Helper and sack withdrawal messages.
- Party Assist, copy-chat, drill lore cleanup, HOTM helper and Secret Stuff audio.
- Some source/menu descriptions still contain placeholders, including Ghost Highlighter/Zealot Glow descriptions. The catalogue preserves those labels rather than declaring them functional.

The separate updater contains release checking/downloading/install handling and updater commands/preferences. The Discord relay contains channel forwarding, client authorization and invite issuance; its README explicitly says the current mod's IRC client is disabled. The UI experiment is an older alternate UNS tree; `Nw ui` is a five-file UI/waypoint reference package, not another full gameplay mod.

## Where to look first for future work

| Desired feature | Most directly relevant local sources |
|---|---|
| Storage-wide item search and location tracking | SkyOcean item sources/search; Skyblocker storage/search overlays |
| Crafting trees, raw materials and owned/missing ingredients | SkyOcean recipe/crafthelper visitors, resolvers and item tracker |
| Crafting/forge recipe data | SkyOcean recipe visitors and SimpleRecipeApi; UNS uses bundled SkyBlock API/RepoLib data |
| Pet XP/HUD | SkyHanni pets/current-pet display and related data/API source |
| Status bars and mining HUDs | Skyblocker fancybars/tabhud/dwarven; SkyHanni mining displays |
| Forge/HOTM/drill tooltip helpers | SkyOcean mining and item/lore |
| Dungeon map, secret and terminal helpers | Skyblocker dungeon; SkyHanni dungeon |
| Garden/visitor/pest tracking | SkyHanni garden; SkyOcean garden/crafthelper |
| Fishing displays/hotspots/wormholes | SkyHanni fishing; SkyOcean fishing |
| Slayer-specific helpers and profit tracking | SkyHanni slayer; Skyblocker slayers; SkyOcean combat/slayer |
| Mineshaft/corpse/fossil tracking | SkyHanni mining; Skyblocker dwarven; SkyOcean mining/mineshaft |
| Conditional keybinds | SkyOcean hotkeys |

These are source-navigation recommendations, not a claim of drop-in compatibility or permission to copy under every project's license. The local project license and notices remain the reference when adapting code.

## Files and reuse

- [Searchable catalogue](catalogue.html): all indexed sources/settings with project/type/search filters.
- [Raw catalogue](catalogue.json): machine-readable entries with project, category, entry type, title, description, relative path and line.
- [Source inventory](inventory.json): file and line totals per source tree.
- Per-project Markdown indexes linked in the source table above.
- Generator: `tools/map-local-features.ps1`. Rerun it to refresh the generated catalogue/indexes; this overview is a manually interpreted companion.

This documentation task does not change the mod, bump its version or build a new JAR.
