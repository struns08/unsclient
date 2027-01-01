# Dungeon overlay stability

A confirmed dungeon session is retained for the same client world and SkyBlock profile even when the sidebar, island API or player data temporarily disappears. These transient refreshes no longer call the whole-run reset that clears `DungeonMap.layout`, matched rooms, found-secret history, puzzle progress and run timings.

Entry still requires positive Catacombs evidence. A real world change, disconnect, known profile switch or disabling all dungeon modules clears the previous session immediately. A positive non-dungeon island signal must remain consistent for two seconds before ending a session without a world change. Signal gaps and recovery cancel that pending exit. Rendering pauses safely while the player is absent, without discarding the map.

Room secret action-bar counters are accepted only when the player is still in the matched room, the reported total agrees with that room's known secret count, and the room has been selected for at least 250 milliseconds. This prevents a delayed completed counter from the previous room from hiding a new room's waypoints. Valid partial and completed counters continue to work normally.

Intentional module switches, F1, inventory screens and the existing Hide in boss / score-map settings retain their existing behavior. Secret markers still depend on a successful room match and the enabled secret categories.

Regression coverage includes long metadata gaps, recovery without map recreation, transient and confirmed exits, world/profile changes, temporary player absence, disconnects, explicit module disable, and delayed/wrong-room secret counters. Live multiplayer rendering still needs an in-game check.
