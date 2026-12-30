# Dungeon Trivia chat recursion fix — 0.24.64

Previously the Trivia solver listened to `ALLOW_GAME`, hid incorrect answers,
and sent a recolored answer with `LocalPlayer.sendSystemMessage`. That client
system message entered the same incoming-message pipeline, matched the same
incorrect answer, and repeated until a StackOverflowError.

Trivia now listens to `MODIFY_GAME` and returns a recolored component directly.
It never emits a replacement message. Original answer text, spacing and the
gold-letter/red-answer style are preserved. Correct answers, unknown solutions,
questions, unrelated messages and overlays retain their original component.

Other local dungeon output—Architect's First Draft prompts, dungeon summaries
and Waterboard notices—uses `ChatComponent.addClientSystemMessage` through
`DungeonChat`, bypassing incoming server-message events while retaining styles
and click/hover actions.

Regression verification checks the event registration and absence of message
re-injection in bytecode, all three answer labels, correct/unknown answers,
unrelated/player messages, text/colors, direct HUD output and 10,000 consecutive
rewrites without growing the text or recursing. Live dungeon play testing is
still separate from these headless checks.
