# Uns

A client-side Minecraft Java 26.3 Fabric mod with a SkyBlock dashboard.

## Install

1. Install Fabric Loader 0.20.1 or newer for Minecraft 26.3.
2. Put Fabric API for 26.3 and the latest `uns-*.jar` in your Minecraft `mods` folder. Remove any older Uns jar first.
3. Join a world or server and run `/uns`. The GUI key is unbound by default and can be set in Settings.

The built jar is in `build/libs/`. The `-sources.jar` file is for development.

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
- Visuals includes block destruction particles and configurable health and mana bars. The bars hide vanilla health and hunger while enabled on SkyBlock. Particles are off on SkyBlock by default.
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
- HUD layout previews the Commission HUD, Powder HUD, Crystal Hollows Minimap, Ability Cooldown HUD and notification card. Drag a panel to move it or its amber corner to resize it. Snap aligns panels with the screen and one another. Disabled panels are visible in the editor.
- The changelog contains local release notes. Webhooks and profit remain placeholders.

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




