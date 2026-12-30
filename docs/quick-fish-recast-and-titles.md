# Quick Fish and rare-drop titles — 0.24.58

## One interaction per phase

Quick Fish now tracks the exact bobber belonging to each cast. It accepts one
matching fishing ding only after the hook has settled in fluid for 750 ms. The
same hook cannot accept the same bite again. New automated casts have a one-second
bite cooldown. This applies to both water and lava; Kuudra remains blocked and
the Crimson Isle remains allowed.

A catch issues one main-hand reel interaction, waits for the old hook reference
to clear, observes a stable empty-hook state, then issues at most one recast after
the configured 100–300 ms interval. It waits for the new hook to appear before
arming another catch. A manual cast during the wait supplies that hook instead
of causing an extra automated cast. Catch accounting is consumed once per cycle.

If either hook update fails to arrive within three seconds, the sequence pauses
and asks for a fresh manual cast. It never repeatedly retries. Opening a menu or
switching away from the rod cancels the pending sequence. While enabled and
holding a rod, held use input is treated as one click so Minecraft's held-right-
click repeats do not fight the automation. It no longer resets Minecraft's global
right-click delay or invokes a generic action that can also try the offhand.

## Animated drop titles

Titles fade and slide into place with a subtle scale pop, then fade upward on
expiry. **Animate drop titles** starts enabled and can be disabled separately in
Rare Drop Alerts settings when Title mode is selected. Motion is time-based rather
than tied to FPS. Repeated drops refresh their lifetime and amount without replaying
the entrance. The format remains `Item (+123% Magic Find) (+4,000 coins)`, and
existing inventory visibility and commission-title priority are preserved.

Verification includes duplicate sound bursts, delayed/failed acknowledgements,
transient null hooks, manual recasts, cancellations, repeated real catch cycles,
Kuudra/Crimson gating and bounded title animation frames.
