# Glowing Enchants

**Visuals → Glowing Enchants** applies the bundled profile viewer's existing
enchantment formatter to normal SkyBlock item tooltips. It starts enabled and
can be switched off independently of Hide Enchant Descriptions.

Maximum-level enchants get bold animated rainbow letters; the immediately
lower tier gets bold gold text. The original enchant table, 2.8-second rainbow
cycle, character offsets and ultimate-enchant styling are reused directly from
`EnchantTooltip.colorize`, rather than maintaining a second set of enchant
maximums or a different animation.

Only complete enchantment rows below the item name are eligible. Descriptions,
stats, prices and unknown text are left intact. Formatting is applied after the
description-hiding callback so its cached lore is not polluted by animation.
Normal inventory/container item tooltip callbacks recalculate the colors when
the tooltip is rendered. The profile viewer keeps its original formatting.

These source changes have not yet been rebuilt or checked in Minecraft.
