# Viewmodel replacement — 0.24.89

**Visuals → Viewmodel** now uses the supplied NoFrills Minecraft snapshot
`cf4c6d8ee3fb2c953d70cab9c1699d1c4d591079` instead of the previous UNS viewmodel.
All five toggles and thirteen numeric settings retain the upstream defaults,
slider limits and steps:

- No Haste, No Equip Animation, No Bow Swing, No Swing Reset and Apply To Hand;
  all default off.
- Swing Speed: 0–100 ticks, default 0 (normal timing).
- Offset X/Y/Z: −2 to 2, default 0, step 0.01. Offhand X is mirrored.
- Scale X/Y/Z: 0–5, default 1, step 0.01.
- Rotation X/Y/Z: −180° to 180°, default 0°, step 0.5°; applied X, then Y, then Z.
- Swing X/Y/Z: 0–2, default 1, step 0.01.

The existing module ID and enabled switch are retained; a fresh installation keeps
the module disabled. Its new options use a separate `viewmodel.*` namespace, so the
old percentage speed, animation cutoff and block-reset options no longer apply.
Their implementation, hooks and tests were removed rather than running alongside
the replacement.

## Minecraft 26.3 adaptations

The original renderer is split between `FirstPersonHandsAndItemsRenderer` and
`FirstPersonHandsAndItems`. Transform order, hand offsets, scale/rotation placement,
equip heights and bow/haste behavior follow the supplied implementation. Swing
duration now comes from the item's `SwingAnimation`. No Swing Reset doubles only
the local player's stored-duration restart threshold in `SwingState`, preserving
the full-cycle wait without doubling the actual animation duration.

This is an adaptation to the installed Minecraft/Fabric APIs, not unchanged binary
upstream code. No unrelated NoFrills features are enabled or bundled. Attribution
and GPL-3.0 license remain in the release and source JAR.

## Menu text

The dashboard font atlas does not contain range dashes and directional arrows.
`SmoothCanvas` now uses readable equivalents for missing symbols in both measuring
and painting: `25–500` displays as `25-500`, and `Options → Controls` as
`Options -> Controls`. Supported glyphs and genuine question marks remain intact.
The existing typeface and menu design are preserved.

## Verification

Checks compare defaults and all slider ranges directly with the local NoFrills
source, verify mapped renderer/equip/swing hooks against Minecraft bytecode, and
compare real font-atlas text measurements and rendered pixels. Live in-game hand
and item animations still need testing after installing the JAR.
