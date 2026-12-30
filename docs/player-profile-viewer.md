# Player Profile Viewer — 0.24.63

Open **General → Player Profile Viewer**, then choose **Open** for yourself or
enter a player name and choose **View profile**. The module starts enabled.
Commands are `/pv`, `/pv <player>`, `/pv <player> <page>` and the corresponding
`/uns pv` forms. Opening is deferred until chat closes.

The nested port contains the original 15 BetterPV tabs, layout, artwork,
navigation, hover handling, inventory rendering and data calculations. Tabs:
Home, Dungeons, Inventories, Pets, Auctions, Collections, Garden, Mining,
Foraging, Fishing, Crimson Isle, Rift, Museum, Bestiary and Events.

The viewer uses the original profile service and session authentication. An
online Minecraft account, service availability and normal service authorization
are required. Disabled/hidden player API data cannot be shown. This port does
not bypass service access rules. Runtime profile loading still needs an in-game
test with a valid session; headless checks cannot verify live data.

The original source and resources live in `profile-viewer/`; the upstream
reference folder remains untouched. Import/version conversion is recorded in
`tools/import-betterpv.ps1`. The workspace owner confirmed port permission;
BetterPV's original license and third-party notices are retained. The original
viewer updater and world cosmetic initialization are inactive; UNS distributes
this component inside the main JAR. The loading-screen `/limbo`/fake-ban easter
egg is disabled. The two old prank classes have since been merged into UNS's
`LoadingTroll.java`; only the explicit local `/ltr` command starts the original
sequence. Remote playback is separately permission-gated and visual-only.
Installing another BetterPV is unnecessary.
Fabric may select a newer separately installed BetterPV; `/uns pv` uses its
public opener, while that standalone mod controls its own `/pv` toggle behavior.

Museum tooltip donation lines now use bold green **✔ Donated** or bold red
**✘ Not donated**. Unsynced museum data remains a neutral prompt to open the
Museum, rather than falsely claiming an item has not been donated.
