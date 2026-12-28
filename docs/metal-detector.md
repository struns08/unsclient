# Metal Detector Solver

Enable in `/uns` → Modules → Solvers → Metal Detector Solver.

The module processes server action-bar treasure distances in Mines of Divan.
Stand still for a quarter second, move a few blocks, then stand still again to
narrow the candidate positions. A nearby loaded Keeper supplies the known mine
layout. Without a Keeper, the worker searches a three-dimensional distance shell
below the player, rather than refusing to start. It supports different standing
heights and can recover from contradictory or delayed readings.

The status HUD uses the chosen Light, Dark or Clear Glass theme. Move and scale it
in the Game HUD editor. Settings include chest color, outlines through blocks,
offscreen guidance tracers, candidate marker limit, distances, coordinates,
optional sound and optional progress messages. A unique chest remains marked
when switching to a shovel. Candidate markers are capped to keep broad searches
from drawing thousands of overlays.

Loot announcements clear the old target and pause readings for 500ms so the old
chest's distance is not immediately reused. Sneak-right-click with the detector
or use Restart search in module settings to reset manually. Normal item use is
not cancelled. Leaving the area, disconnecting or changing worlds clears the
search and pending results. A brief missing scoreboard-area line has a 2s grace
period; moving to another named area clears immediately.

Source references: repository snapshot `ebdab83`, Skyblocker `MetalDetector.java`
and its upstream tests; SkyOcean and SkyHanni `MetalDetectorSolver.kt`. See
`THIRD_PARTY_NOTICES.md`. The search, timing and overlay code are in
`MetalDetectorSearch.java`, `MetalDetectorReadings.java`, `MetalDetectorSolver.java`
and `MetalDetectorOverlay.java`.

Functional verification:

```powershell
$env:JAVA_HOME = 'E:\SKYBLOCK\.tools\jdk\jdk-25.0.5.1+2'
$env:GRADLE_USER_HOME = 'E:\SKYBLOCK\.gradle'
& '.\.tools\gradle-9.6.0\bin\gradle.bat' -I scripts/verify-metal-detector.init.gradle verifyMetalDetector --offline
```

The checks cover upstream fixtures, all 42 known chest offsets, comparison with a
brute-force 3D geometry oracle, no-Keeper searches, stale-reading recovery, fixed
positions, loot cooldown, Keeper changes and offscreen/behind-camera tracers.
They run without a game window; live Hypixel packet timing and GPU rendering
still require an in-game check.
