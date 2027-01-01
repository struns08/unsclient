# Spirit Leap replacement — 0.24.84

**Dungeons → Party → Large Spirit Leap map** defaults on alongside the existing
Spirit Leap overlay and Leap map switches. It replaces the chest background, slot
grid and inventory with one central map and one row of teammate cards. The old
left-hand class/health list is hidden when the health row is enabled, including
when using the smaller legacy map layout.

- Click a larger teammate head, or anywhere inside their room if they are the
  only eligible teammate in that connected room.
- Click the teammate's full health card when several players share a room,
  their map position is unavailable, or the party has entered the boss room.
- Hovering a target highlights its card and head. Keys 1–4 remain available.
- Escape, the inventory key and the top-right close button close the menu normally.

The original server menu stays alive. Rendering is replaced within its existing
container screen; there is no close/reopen cycle. All mouse buttons, scrolling and
unused keys are consumed by the replacement interface so hidden inventory slots
cannot receive clicks, drops or hotbar swaps. The actual destination slot and its
current player name/dead/offline state are rechecked immediately before leaping.

Outside entity range, map decorations follow the alive server tab-list order, as
in the supplied Skyblocker source. Own/dead players are excluded, partial or duplicate
indices are rejected, and loaded-player positions cross-check the association.
Unresolved positions fall back to clickable player cards instead of guessed names.

The responsive layout shares its bounds with mouse hit testing. Focused checks
cover screen sizes, card/map overlap, room ambiguity, tab-order mapping and existing
HP parsing. The build checks the Minecraft 26.3/Fabric APIs; live in-game interaction
still needs verification.
