# Vanquisher tracker and Spirit Leap — 0.24.79

## Vanquisher pity

Enable **Combat → Vanquisher Tracker**. Move and resize it in **HUD editor → Game HUD**.
Background, progress bar, Crimson-Isle-only visibility and Light/Dark/Glass design are configurable.

The tracker reads Hypixel's **Pity tab widget** or the **Vanquisher entry in `/pity` → Crimson Isle Pity**.
Enable that widget for live server updates while grinding. Opening the Pity menu provides a snapshot;
it cannot keep that snapshot advancing once closed if the server isn't sending a visible widget.
The HUD explains how to sync rather than inventing a starting count. Percentage-only data is labelled
as an estimate. Last synced values persist separately for each account and SkyBlock profile.

An actual game message `A Vanquisher is spawning nearby!` resets the player's counter. Player-chat
lookalikes, nearby entities, other players' kills and Combat XP aren't counted as personal progress.

Pity reaches its threshold after 750 eligible kills, with the next eligible kill guaranteed.
Reference: [Pity and RNG Meters](https://hypixelskyblock.minecraft.wiki/w/Pity).

## Spirit Leap

**Dungeons → Party** contains **Clickable leap map** and **Leap health panel**, both on by default
when the Party and Spirit Leap overlay features are enabled. The map fits the space to the right of
the inventory. A head click uses the matching player-head slot in the current Spirit Leap container.
The screen transform is shared with hit testing; outside-map clicks keep normal inventory behavior.

Only positions identified by a live teammate entity or a named server map marker can trigger a leap.
Unnamed map decorations remain display-only: assigning them by list order could choose the wrong
player. Dead/offline/self targets, stale positions and duplicate clicks are excluded. The head slot,
item name, availability and current screen are checked again immediately before clicking it.

The health strip is centered above the inventory, with player heads, class-colored names and current
server scoreboard HP. Missing HP is shown as unavailable; no maximum-health number is fabricated.
Normal 1–4 leap shortcuts continue to work and share the same destination checks.

## Verification

Pure rule tests cover every exact pity count, percentage estimates, unrelated counters, wrong
drop-chance text, GUI sizes, scaled map coordinates, ambiguous targets and scoreboard health.
Gradle compilation/build verify the actual Fabric/Minecraft mappings. Live multiplayer UI behavior
still needs an in-game check; compilation is not a claim of a live Hypixel test.
