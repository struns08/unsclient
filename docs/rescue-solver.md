# Rescue Solver — 0.24.61

Enable **Solvers → Rescue Solver**. It starts disabled. Open the **Rescue** quest
at your faction's Quest Board so slot 22 supplies the mission tier. Talk to the
recruiter and then Undercover Agent as usual. Only real game messages drive the
mission; ordinary player chat cannot start or reset it.

The port retains the original route coordinates, 1-block colored platforms,
5-pixel connecting lines, grounded 3.5-block step detection, moving look-ahead
platform, rainbow cycle, original translucent-blue single color, capture reset,
agent navigation and quest-board retry flow. The platform count and route
selection follow the original helper. It does not move or interact for you.

Settings: agent path, hostage path, automatic/manual faction, Barbarian S1/S2,
look ahead (1–10, default 2), rainbow color, and ARGB single color (default
`3C0000FF`). Automatic faction comes from the game's reputation data. Use the
manual faction option if that data has not arrived. A reset-progress button
restarts the current route without guessing its tier.

Routes include Mage A–D and Barbarian A–D/S1/S2. **Mage S is unsupported in the
original data** and reports that limitation instead of displaying another tier.
The full bundled Crimson Isle graph routes around the four original unsafe
guard/failure areas while parkour is active. Navigation is recomputed at most
once a second when the player moves, not every rendered frame. Island changes,
profile changes, disabling the module and mission cancellation clear active
paths. Route data is bundled; no runtime download is needed.

Headless checks cover bundled route counts, tier parsing, graph reachability and
guard avoidance, grounded progress, reset/completion, moving preview and original
color defaults. Native rendering and the live NPC/menu flow still require a
Minecraft play test.
