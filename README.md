# Uns

A client-side Minecraft Java 26.3 Fabric mod with a SkyBlock dashboard.

## Install

1. Install Fabric Loader 0.20.1 or newer for Minecraft 26.3.
2. Put Fabric API for 26.3, Fabric Language Kotlin 1.14.4+kotlin.2.5.0 or newer and the latest `uns-*.jar` in your Minecraft `mods` folder. Remove any older Uns jar first.
3. Join a world or server and run `/uns`. The GUI key is unbound by default and can be set in Settings.

The built jar is in `build/libs/`. The `-sources.jar` file is for development.

## Dungeons

Open `/uns` → Modules → Dungeons and enable the groups you want. Uns includes
the room data and solvers. SkyHanni and Skyblocker are optional. If either is
installed, disable equivalent overlays in one mod to avoid duplicate markers.

- **Run Overview** estimates score from the sidebar and tab list, including Blood and boss completion. It also shows the next objective, splits, milestones and deaths. Keep dungeon stats and puzzles visible in the Hypixel tab widgets.
- **Dungeon Map** scans loaded chunks on entry using 140 room definitions. Additional rooms appear as their chunks arrive. Unvisited rooms stay dim until a party member enters or the server marks the room explored. Hold **Peek rooms** to show names and counts. Use **Rescan** or **View map** in the settings to refresh or inspect the layout.
- **Dungeon Secrets** includes 138 detailed room templates for rotation, puzzle and waypoint matching. Use arrow keys to switch rooms and heights in the preview. Secret Tracker uses its own particle trail.
- **Room Puzzles** covers Blaze, Boulder, Creeper Beams, Ice Fill, Silverfish, Teleport Maze, Three Weirdos, Tic Tac Toe, Trivia and Water Board. **Floor 7** adds five terminal types, four devices, Spring Boots and Goldor progress.
- **Dungeon Mobs** and **Dungeon Bosses** include starred enemies, class colors, entity filters, Blood Camp, the Professor, Livid and Terracotta.
- **Dungeon Party** covers Party Finder, Spirit Leap, class levels and alerts. The leader can choose **Reparty** and confirm to disband and reinvite the current party. Automatic announcements and secret sharing are off by default. Optional sharing sends room data through party chat to other Uns clients. Player secret counts cover observed and shared finds only.
- **Dungeon Loot** covers chest value, Kismet costs, Croesus history, salvage and merchant hints. A question mark means price data is incomplete. Visit each Croesus page to include it in the counts. Check the optional recolored items pack in Minecraft's Resource Packs menu.
- **Dungeon Extras** includes Dungeon Hub race routes, instance cooldown, Architect reminders and chat filters.

### Dungeon modules

Click a card to enable it and use its gear to open settings. All map features are available in **Modules → Dungeons**.

- **Dungeon Info** shows secrets found, remaining and total, crypts, S+ minimum, death penalty, score and Mimic. A plus after a count indicates a partial scan. Place the panel under the map, position it separately in the HUD editor or split it off in the boss fight.
- **Wither Doors** highlights upcoming doors and lists their coordinates along the route to Blood.
- **Star Mob Radar** adds dots or heads to the minimap. Switching it on enables Dungeon Map. **Star Mob Boxes** draws boxes in the world with its own color.
- **Mimic Finder** checks for extra trapped chests on F6, F7, M6 and M7. Enable Dungeon Map to see the room highlighted.
- **Party Stats** tracks clears, solo clears, secrets and deaths. Select **Visits** beside a player or **Room visits** for the whole party. Clear estimates depend on player positions when checkmarks appear. A question mark means no secret finds were observed or shared.
- **Dungeon History** saves layouts in `config/uns-dungeons.jsonl` when enabled. Select a floor to browse layouts, view statistics or open the secret graph. The viewer has navigation buttons and also supports Tab and the arrow keys. Averages use complete scans. Lower layout ratings mean easier rooms. **Paste & view** previews an IllegalMap layout from the clipboard.
- **Room Editor** saves personal definitions for unknown rooms. Stand in the room, enter a name, select its type, secret count and clear type, then choose **Save room**. Use **Add signature** for another layout of a named room. Removing an entry restores bundled data. Optional GitHub data refresh and update alerts are off by default.
- In **Dungeon Secrets → Personal markers**, use the targeted block or enter relative X Y Z coordinates. Save or remove a named pin, mark a secret found or missing, or reset the room markers.

## What is included

- Zealot Outline (Combat) and Ghost Outline (Visuals) highlight visible mobs in The End and the Dwarven Mines. Both use Render Chest, the same library bundled by Skyblocker.
- Visuals → Custom Outline respects walls. Custom Glow works through walls and keeps existing Entity Glow settings. Outline takes priority when both match.
- Each module has its own color. Ghost and Zealot detection is automatic. Only Custom Glow and Custom Outline have two comma-separated lists. Match names such as `Zealot, Shellwise` (partial or exact), or exact mob types such as `enderman, minecraft:cave_spider`. A match in either list is enough.
- Freelook orbits the player independently of player rotation. The camera passes through blocks. Set its optional key and distance in Config, or scroll to adjust distance while active.
- Ability Ready can independently enable its local chat message, center-screen title and notification card. The title and card can appear together.

- The Modules page has searchable, individually selected categories. `/uns` remembers the last page you opened locally.
- Hide Player in Third Person hides your own character in third-person view.
- Its Config option can keep held items visible. Emissary Markers can mark only the closest location.
- Time by Place can be sorted by time or name. Ability Ready has a configurable title size.
- Ability Ready announces Pickobulus, Mining Speed Boost and Maniac Miner in local chat, with independently selectable center-screen title and shared notification card outputs.

- Experimentation Solver remembers Chronomatron, Ultrasequencer and Superpairs boards. Enable it in Modules and configure incorrect-click blocking.
- Visuals → Fancy Bars shows Health, Mana, Vitality, Speed and Defence. Set each color in the module and drag or resize each bar in the HUD editor. Vitality and Defence are hidden in the Rift. Vanilla health and hunger are hidden while Fancy Bars is active on SkyBlock. Block destruction particles are off on SkyBlock by default.
- Select Follow default in a module to use the global Default HUD design. The same option in color pickers follows the client accent.
- Item Rarity colors item backgrounds in the player inventory, Ender Chest and backpacks on SkyBlock. Its Config menu adjusts the highlight size. Other container screens are excluded.
- Rare Drop Alerts can filter by minimum rarity and ignore comma-separated, case-insensitive item-name fragments. Pet and crop drops count as Rare for the minimum-rarity filter. Its Config independently controls whether drops use cards, along with sound, duration and size.
- Skill XP tracks each gain shown in the action bar, including repeated rewards of the same size.
- XP diagnostics automatically keep the latest 256 XP/skill/Pickobulus-related action-bar entries in `config/uns-xp-debug.log`. The log stays local and is not uploaded.

- Profile with local playtime, client launch count, a 30-day activity chart, and time by scoreboard location.
- Modules with independent playtime and location tracking toggles.
- Mining → Commissions Markers shows approximate landmarks for active Dwarven Mines and Glacite gemstone commissions.
- Commission and Emissary Marker configs control label backgrounds and marker colors. Commission labels can show the related task on a second line.
- Emissary Markers shows known Dwarven Mines emissary locations. Its Config menu selects always visible or only when a commission is completed.
- Fetchur Solver displays the answer in local chat by default; its Config independently switches to a notification card and sets its duration.
- Puzzler Solver marks the target block and sends its coordinates in chat by default; its Config independently switches to a notification card and sets its duration. The mark disappears when broken or after 15 seconds.
- Waypoint inputs are checked every client tick. Waypoints are projected every frame.
- Commission HUD and Powder HUD display values from the player list in compact, scoreboard-style rows with configurable colors.
- Ability Cooldown HUD displays items with active server-reported cooldowns, or tracks ability cooldowns from item lore when used. It hides when none are active.
- Event Alerts can send multiple reminders per scheduled SkyBlock event; start, 1, 5 and 10 minute reminders have independent switches. Forge Alerts immediately report newly finished slots, then repeat every 10 minutes while any slot is ready, anywhere on SkyBlock. Alerts are sent in chat and on-screen. Fire Sale Alerts notify when sale items appear. Each is an independent module with its own card duration.
- Drop, Fetchur, Puzzler, Ability Ready, event, forge and Fire Sale alerts share the same dark card design. Each source has its own enable/card setting; there is no global notifications switch. Cards default to the bottom-right and share a movable/resizable HUD-editor slot.
- Crystal Hollows Minimap uses Skyblocker's regional map asset and shows your position and discovered locations.
- Settings with a configurable GUI keybind.
- Utility → Auto Clicker repeats the left-click action while its bound key is held. Its target is adjustable from 1 to 10 CPS with ±10% scheduled interval variation. Use Config to bind a key or mouse button and adjust the slider. It is disabled and unbound by default. It pauses in menus and outside a world. Actual timing depends on client ticks.
- Utility → Programmable Farmer holds attack and alternates between two sets of movement keys. Enable the module, bind Start / pause and select one or more keys per lane, for example W + A and W + D. Turns start when both X and Z stop changing. Opening a menu, losing focus, a server position or rotation correction, or disconnecting pauses the route. Press the key again to resume the saved lane.
- To set a finish, stand on the last block and choose Farm end → Set here. Reaching it releases the controls, saves lane 1 and sends `/warp garden` once. The farmer stays paused after warping. Starts, turns and the warp each have a random 0.5–1.5 second delay.
- Utility → Red Sand/Mycelium Farmer follows a loop in file order, starting near your current position. Expand Route and choose Add here at each waypoint, or Remove next to a point. The list uses `config/rsm_route.txt` with one `X Z [Y]` entry per line. Bind Start / stop, keep a shovel in the hotbar, and start within four blocks of a loop with at least four points. Drill ability and Filet O' Fortune are independent options. Both use items from the hotbar and switch back to the shovel. The filet timer starts when the stack count drops.
- Both farmers pause on unexpected movement or rotation, server corrections, an open menu or loss of focus outside the preview. A safety stop plays three anvil sounds and restores the game window. A blocked path stops the Red Sand farmer. In the Garden, a wall switches lanes without an alarm.
- General → Crafting Helper shows ingredient icons, synced counts and progress. Open a recipe in the item browser and click Track. Click a craftable ingredient to expand it. The panel fits up to 8 cards or 12 compact rows and docks to the right while the recipe book is open. If the right edge is too narrow it can move above the inventory. Closing the book restores your layout.
- Utility → Slot Swapping lets you bind a key or mouse button. Hover your first slot and press the binding, then repeat on a second slot. Shift-click either end to exchange items. Hover either end to see the link or press the binding again to remove it. Pairs persist across sessions and cover player inventory, armor and hotbar slots. Armor restrictions still apply.
- Utility → Diana works in the Hub with an Ancestral, Archaic or Deific Spade in the hotbar. Enable Guess Next Burrow for spade and arrow predictions, Nearby Detection for particle markers and Nearest Warp for optional suggestions. Only the Warp Key triggers a warp. Exclude unavailable destinations in Warp.
- Diana → Sharing is off by default. When enabled, Instant Share posts rare mob coordinates to party chat. Disable Instant Share to send them manually with the Share Key (Y by default). The send and receive lists are independent.
- Diana → Profit and Creatures have session and profile totals. Set their options individually or use the shared defaults under Trackers. Keep sack notifications enabled for drops sent to sacks. Move both trackers in the HUD editor. Warp prompts appear as centered text.
- Utility → Custom Profit Tracker uses the items you select. It combines inventory changes with signed sack notifications, allowing 1.5 seconds to match transfers and automatic compaction. Keep sack notifications enabled for sack gains. Compare Bazaar prices uses the better of NPC and Bazaar instant sell prices. Turn it off for NPC prices alone. Changing islands keeps the session, while disconnecting or changing the tracked list resets it.
- Visuals → Picture in Picture lets F11 switch between your game and a small click-through preview on Windows or X11. Press F11 again to return. The preview limits rendering to 30 FPS and three chunks. Disable the standalone RSM mod to avoid duplicate controls and markers.
- HUD layout previews the Commission HUD, Powder HUD, Crystal Hollows Minimap, Ability Cooldown HUD and notification card. Drag a panel to move it or its amber corner to resize it. Snap aligns panels with the screen and one another. Disabled panels are visible in the editor.
- The changelog contains local release notes. The dashboard profit tile is separate from the Custom Profit Tracker HUD.

Playtime is counted while a world is loaded. Location tracking records recognized sidebar areas on Hypixel SkyBlock only. Unrecognized areas are skipped. Statistics and toggles are saved locally in `config/uns.properties`. Client starts count each time the mod initializes.

Mining features read client chat, the tab list and sidebar. Crystal waypoint sharing is always enabled while the map is active. It exchanges discovered coordinates with Skyblocker users in the same lobby. Sharing uses the Hypixel Mod API for the lobby ID and connects to hysky.de and ws.hysky.de. Authentication sends the Minecraft profile ID, public profile key and signed random verification data. The private key stays on the client. The service may reject authentication or be unavailable.

The regional map and status-bar artwork come from Skyblocker under LGPL-3.0. License texts are included in `META-INF/licenses`. Dwarven commission coverage includes Lava Springs, Cliffside Veins, Rampart's Quarry, Upper Mines and Royal Mines. Glacite coverage includes Aquamarine, Onyx, Peridot and Citrine with a limited set of approximate anchors.

## Build

Use JDK 25 and run:

```powershell
.\gradlew.bat build
```

For a development client, run `.\gradlew.bat runClient`. The first build downloads Minecraft and Fabric dependencies.

The dashboard uses Space Grotesk typography, black surfaces with pink and lavender accents, top navigation, and a reorganized profile and module grid. Pink is the default accent across the dashboard, HUD widgets, and notifications; other themes and HUD colors remain selectable. Antialiased text and vector shapes render at high resolution with smooth page, hover and scrolling transitions. Existing local statistics are retained when upgrading. Playtime is saved every 10 seconds and when leaving a world.

This is an independent client mod. Check Hypixel's current rules before using any mod on the server.




