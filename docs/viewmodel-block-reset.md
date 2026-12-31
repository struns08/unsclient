# Viewmodel block reset

**Visuals → Viewmodels → Reset on every block** keeps the existing saved toggle and also resets on a fresh attack press.

A new accepted mining target starts a fresh first-person stroke using the current swing-speed and animation-cutoff settings. Continued mining on the same block does not repeatedly reset it. A completed block clears the target so that a regenerated block at the same position can start a fresh stroke too.

Minecraft's post-break cooldown can return a successful mining result without beginning another block. Those ticks no longer count as new targets. Nested `continueDestroyBlock` → `startDestroyBlock` calls are handled once, and the vanilla swing immediately following a manual visual reset cannot buffer an unwanted extra stroke. Initial click and block-start callbacks are also coalesced into one restart.

World, player, hotbar slot and held-item identity are tracked. Item lore/fuel updates and looking at a different face of the same block do not create another target. Only first-person animation timing changes; vanilla mining results, delays and network actions remain intact.
