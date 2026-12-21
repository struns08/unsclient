# Uns

A client-side Minecraft Java 26.3 Fabric mod with a SkyBlock dashboard.

## Install

1. Install Fabric Loader 0.20.1 or newer for Minecraft 26.3.
2. Put Fabric API for 26.3 and `uns-0.17.2.jar` in your Minecraft `mods` folder. Remove any older Uns jar first.
3. Join a world or server and run `/uns`. The GUI key is unbound by default and can be set in Settings.

The built jar is in `build/libs/`. The `-sources.jar` file is for development.

## What is included

- Entity Glow outlines entities matching comma-separated names. Configure exact or partial matching and outline color in Modules.
- Freelook toggles a detached third-person camera. Set its optional key and distance in Config, or scroll to adjust distance while active.
- Ability Ready can disable its local chat message independently of the on-screen title.

- The Modules page has a searchable library. `/uns` remembers the last page you opened locally.
- Hide Player in Third Person hides your own character in third-person view.
- Its Config option can keep held items visible. Emissary Markers can mark only the closest location.
- Time by Place can be sorted by time or name. Ability Ready has a configurable title size.
- Ability Ready announces Pickobulus, Mining Speed Boost and Maniac Miner in local chat and on screen. Its configuration controls the title color and duration.

- Experimentation Solver remembers Chronomatron, Ultrasequencer and Superpairs boards. Enable it in Modules and configure incorrect-click blocking.
- Visuals includes block destruction particles, a configurable colored creeper outline in the Dwarven Mines, and configurable health and mana bars. The ghost setting can limit outlines to visible entities. The bars hide vanilla health and hunger while enabled on SkyBlock. Particles are off on SkyBlock by default.
- Item Rarity colors item backgrounds in the player inventory, Ender Chest and backpacks on SkyBlock. Other container screens are excluded.

- Profile with local playtime, client launch count, a 30-day activity chart, and time by scoreboard location.
- Modules with independent playtime and location tracking toggles.
- Mining → Commissions Markers shows approximate landmarks for active Dwarven Mines and Glacite gemstone commissions.
- Emissary Markers shows known Dwarven Mines emissary locations. Its Config menu selects always visible or only when a commission is completed.
- Fetchur Solver displays the requested item in local chat when a recognized clue appears.
- Puzzler Solver marks the target block and sends its coordinates in local chat. The mark disappears when broken or after 15 seconds.
- Waypoint inputs are checked every client tick. Waypoints are projected every frame.
- Commission HUD and Powder HUD display values from the player list using Uns styling. Powder rows include Minecraft item icons.
- Crystal Hollows Minimap uses Skyblocker's regional map asset and shows your position and discovered locations.
- Settings with a configurable GUI keybind.
- Utility → Auto Clicker repeats the left-click action while its bound key is held. Its target is adjustable from 1 to 10 CPS with ±10% scheduled interval variation. Use Config to bind a key or mouse button and adjust the slider. It is disabled and unbound by default. It pauses in menus and outside a world. Actual timing depends on client ticks.
- HUD layout opens a preview of the Commission HUD, Powder HUD and Crystal Hollows Minimap. Drag a panel to move it or its amber corner to resize it. Snap aligns panels with the screen and one another. Disabled panels are visible in the editor.
- The changelog contains local release notes. Webhooks, profit and EXP remain placeholders.

Playtime is counted while a world is loaded. Location tracking records recognized sidebar areas on Hypixel SkyBlock only. Unrecognized areas are skipped. Statistics and toggles are saved locally in `config/uns.properties`. Client starts count each time the mod initializes.

Mining features read client chat, the tab list and sidebar. Crystal waypoint sharing is always enabled while the map is active. It exchanges discovered coordinates with Skyblocker users in the same lobby. Sharing uses the Hypixel Mod API for the lobby ID and connects to hysky.de and ws.hysky.de. Authentication sends the Minecraft profile ID, public profile key and signed random verification data. The private key stays on the client. The service may reject authentication or be unavailable.

The regional map and status-bar artwork come from Skyblocker under LGPL-3.0. License texts are included in `META-INF/licenses`. Dwarven commission coverage includes Lava Springs, Cliffside Veins, Rampart's Quarry, Upper Mines and Royal Mines. Glacite coverage includes Aquamarine, Onyx, Peridot and Citrine with a limited set of approximate anchors.

## Build

Use JDK 25 and run:

```powershell
.\gradlew.bat build
```

For a development client, run `.\gradlew.bat runClient`. The first build downloads Minecraft and Fabric dependencies.

The dashboard uses Space Grotesk typography, a midnight violet palette with teal accents, top navigation, and a reorganized profile and module grid. Antialiased text and vector shapes render at high resolution with smooth page, hover and scrolling transitions. Existing local statistics are retained when upgrading. Playtime is saved every 10 seconds and when leaving a world.

This is an independent client mod. Check Hypixel's current rules before using any mod on the server.




