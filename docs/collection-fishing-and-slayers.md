# Collection log, Slayer summary, Fishing and tooltips — 0.24.57

## Rare-drop Collection Log (General)

Enable logging, then open the searchable history from its settings or `/uns drops`.
It records server rare-drop/reward/pet/crop announcements independently of the
on-screen rare-drop notification toggle. Player-authored imitations are ignored.
Entries contain the item, amount, local timestamp, island, Magic Find when present,
price source and total value captured at drop time. Choose NPC sell (default) or
Bazaar instant sell. Unknown prices remain explicitly unknown. Up to 1,000 entries
are stored separately for each synced SkyBlock profile under `config/uns-drop-log`.
It cannot recover drops that happened before logging was enabled.

## Slayer Session Summary (Combat)

Independent of Slayer Assist. Its movable HUD displays bosses slain, average timed
fight duration, observed quest payments, drop value and net value. Reset the session
from settings; disable the background or choose a normal HUD design if preferred.

Completions are deduplicated between server chat and the scoreboard. Fight timing
starts when a boss spawn is observed. Base Slayer materials use combined inventory
and sack balances; rare announcements are valued separately without counting those
base materials twice. Storage menu changes and world synchronization are baselines.

Quest costs are inferred from purse decreases close to a confirmed quest start,
or explicit auto-slayer bank-payment messages. Unknown payments and unavailable
prices are flagged rather than invented. Costs are not assumed from a fixed tier
price, which would ignore discounts. Choose NPC/Bazaar pricing; all money is gold.

## Fishing (General)

The first Fishing helper fills hotspot circles with a translucent surface in the
observed ring-particle color. Hotspot information labels identify centers above
water/lava, and multiple particles establish the radius. Observations are bounded
and favor the most frequently observed radius to reduce flicker. Normal dust uses
its actual RGB; Crimson Isle smoke uses a neutral gray because that particle packet
does not carry a color. Outline and fill are independently toggleable; opacity is
configurable. Markers clear on despawn/world changes. This does not automate fishing.

## Scrollable Tooltips (Visuals)

Oversized native tooltips move upward when the mouse wheel scrolls down, and back
down when scrolling up. The whole tooltip, including its original border, moves;
there is no new tooltip design or extra scrollbar. Position resets when hovering
a different item or changing screens. Scroll speed is configurable. Disabling the
module restores normal tooltip behavior; this previously existing helper starts on.

Rare-drop titles now use `Item (+123% Magic Find) (+4,000 coins)`. The Magic Find
group appears only when the server supplied it. The coin group is the total for
the displayed quantity, using the title's configured price source.
