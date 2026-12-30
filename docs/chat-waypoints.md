# Chat Waypoints — 0.24.55

General → Chat Waypoints. Enabled by default; independently toggleable.

Player and server messages containing coordinates get a second line:

`[UNS] Display waypoint [SHOW WAYPOINT]`

The prefix follows the normal purple/bold UNS style. The button is blue and
bold; the other message text is regular. Its hover text shows the coordinates.
Accepted forms include `X: 123, Y: 64, Z: -456`, `123, 64, -456` and `123 64 -456`.
Decimals are floored to the block position. Invalid/out-of-world coordinates and
ordinary version strings are ignored.

Sale/purchase messages and grouped money amounts are excluded. An unlabeled
compact value such as `123,100,200` looks like one money amount, so write it as
`coords: 123,100,200`, add spaces (`123, 100, 200`), or use explicit X/Y/Z labels.
The parser also avoids taking just three pieces out of a larger grouped number.

Clicking the button creates a marker for **60 seconds from that click**. Reusing
a coordinate refreshes one marker, without creating duplicates. Up to 16 markers
are kept. Guidance stays on the screen edge when a point is behind/offscreen.
The label shows coordinates, integer distance and remaining seconds, using the
selected HUD design and configurable waypoint color.

Remove markers with `/cwaypoint clear`, or Shift-left-click a waypoint label.
Open chat to get a mouse cursor; labels stay visible over chat and expose the
removal hint. You can also aim the crosshair at a label and Shift-left-click
without opening chat. A consumed click does not also attack a block or activate
an underlying chat link.

World changes and module disable clear the active points. Offers expire after
five minutes and belong only to the world in which the message was received.
Old chat buttons cannot create a point in a new world. All commands and markers
are local; no coordinate message or command is sent back to the server.

The display-layer hook retains the original message and appends a separate styled
line, so other modules' chat-message detection is unaffected. Local UNS feedback
does not recursively generate waypoint buttons.
