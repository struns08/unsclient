# Client additions — UNS 0.24.51

- **Visuals → Etherwarp Overlay:** NoFrills landing validation and full-block ray
  rules, including 57-block base range, tuned transmission, sneaking AOTE/AOTV,
  Etherwarp Conduit, fence/wall adjustment, full body clearance, valid/invalid
  fill and outline colors, three render styles and optional custom/pingless sound.
- **Visuals → Viewmodels:** the original UNS Held Item Visuals implementation,
  restored from the pre-0.24.49 backup. Original size, position, swing-percent,
  cutoff and restart-on-click/new-block controls remain. NoFrills' Viewmodel
  implementation and additional controls have been removed.
- **General → Confirm Disconnect:** optional confirmation on the multiplayer
  pause menu's Disconnect button. Confirm invokes the original action. Cancel
  returns to the pause menu. It does not intercept kicks or connection failures.
- **General → Command Keybinds:** add an entry, bind a keyboard key or mouse
  button, and enter a command such as `/warp forge` or `/uns items`. Each press
  runs once, while in SkyBlock with no menu open. Bindings are stored in UNS
  settings and apply immediately. Existing aliases are no longer intercepted;
  old configured command text is retained with the key initially unbound.
- **Utility → Mouse Lock:** enable the module, set a key in its config (or Controls),
  then press to toggle mouse-look. Garden-only by default, optionally all SkyBlock.
  World changes/module disable/unsupported location reset the lock. No attack,
  jump, movement or other key is held or rebound by the module.

New modules start disabled. Viewmodels retains its existing enabled setting.

**Notifications → Rare Drop Alerts** has mutually exclusive **Notification card**
and **Title** modes. Title mode uses SkyHanni-style text only, for example
`+ 2x Glacite Jewel (4,000 coins)` when the selected quote totals 4,000 coins.
Choose NPC sell (default) or Bazaar instant-sell. Values use the full displayed
quantity, and money is gold. Missing quotes show `(Price unavailable)` rather
than a fabricated price. Repeated identical drops aggregate and restart the title
timer. Real alerts wait while a menu is open or Commission Completed has priority.
The manual preview can be shown in the client menu. Changing mode clears only
rare-drop cards/titles, preserving fuel/event notifications. Individual sound,
duration, rarity/ignore filters and text size still apply.

The misplaced configurations for Etherwarp, Confirm Disconnect, Command Keybinds
and Mouse Lock are now routed through the main module dialog instead of the
dungeon-only settings branch.

Slayer fixes cover color-code/spacing normalization, exact completion and failure
messages, scoreboard `Boss slain!`, duplicate completion notices, server/world
resets, 1.5-second tolerance of missing scoreboard quest lines, and preserving a
fight's start time when a scoreboard or armor-stand observation briefly disappears.
Raw server chat is read before other message filters, with player chat rejected.
Time/PB notices retain blank separators, a bold UNS prefix, ordinary message
text and green times/PB text. The body is not bolded.

Source: NoFrills `cf4c6d8ee3fb2c953d70cab9c1699d1c4d591079`; GPL-3.0 attribution
and complete adapted source are included in the release. Live server timing,
landing edge cases and first-person appearance still require in-game testing.
