# Foraging and loadout modules — 0.24.54

All three modules are disabled by default and have independent toggles.

## Tree Regrowth Timer (Visuals)

Your successful local log cuts and nearby server log removals associated with
your recent chopping create grouped tree markers. This also covers trees that
use server-controlled health. Nearby Sweep cuts share a marker. Returning logs
remove their marker. World changes clear all active markers.

The countdown is **an estimate**, shown with `~`, not an authoritative server
respawn time. The fallback is configurable (5–600 seconds, initially 60).
Optional learning records observed return times for each island/wood type.
You can change marker color/range or clear active markers. Work unloaded or
unobserved by the client cannot establish an exact respawn time.

## Equipment Presets Reminder (General)

Choose Mining, Foraging, Fishing, Farming, Combat or Dungeons, then save the
equipped loadout. Each activity preset has its own enabled switch and editable
pet, armor IDs and equipment IDs. Blank fields skip that check. Open Pets and
Equipment first so the API knows your equipped items; unknown data is described
as needing sync, not reported as a confirmed wrong pet/equipment.

The module waits four seconds after entering a recognized activity and sends
one mismatch reminder. Correcting the loadout arms a future reminder. Chat and
notification cards have separate switches. It never equips anything or opens a
menu. Presets match item IDs and pet types, not reforge, rarity or pet level.

## Foraging Session Tracker (General)

The movable/scalable HUD shows raw-equivalent wood gained, Foraging XP, XP/hour,
session profit, profit/hour and elapsed session time. It follows the normal HUD
design setting and optionally hides its background.

Counting uses **one combined inventory + sack snapshot**; it does not add sack
event gains a second time. Existing balances are the baseline. Short asynchronous
inventory/sack transfers and 160:1 compaction balance within a material family
before gains settle. Opening menus, joining an island or changing profile rebases
the balance, so storage synchronization is not counted as a harvest. Gains during
those brief baseline windows are deliberately ignored. Backpacks and Ender Chest
stock are not harvested session gains.

Prices are selectable between **NPC sell** (default) and **Bazaar instant sell**.
The mode can change without resetting gains. Missing quotes are explicitly noted;
the tracker does not silently substitute a different price mode. Valuation uses
the credited raw/enchanted item forms; the wood count is always a raw equivalent.
XP uses the API's parsed skill-gain events, not inventory counts. Elapsed time
pauses outside supported foraging locations and while disconnected. A reset button
starts a fresh session without counting existing inventory/sacks.
