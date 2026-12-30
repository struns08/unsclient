# LoadingTroll — 0.24.65

`LoadingEggFinale.java` and `FakeBanScreen.java` are merged into
`src/client/java/dev/uns/client/LoadingTroll.java`. The original loading-screen
auto-trigger remains disabled. The explicit local command is `/ltr`.

## Local command

`/ltr` plays the original local sequence: close the profile viewer if open,
wait 900–1100 ms, send `/limbo`, wait 500–1000 ms and display the original
fake-ban screen. As in the original, **this local command disconnects your own
client** to display the screen. The vanilla layout, text, colors, seven-character
randomized ban ID, button widths, text spacing and Rickroll link are retained.
No music is downloaded or played by the mod.

## Remote visual requests

`/ltr <username>` uses the existing Node relay protocol from
`E:\SB RELAY\index.js`:

1. Client sends `{"type":"auth","username":"...","token":"..."}`.
2. Relay replies `{"type":"authenticated"}`.
3. Client re-applies its saved permission with `{"type":"opt_in","enabled":true|false}`.
4. Sender sends `{"type":"birthday_request","target":"..."}`.
5. Receiver handles `{"type":"birthday_invite","from":"..."}`. Sender gets `delivered` or `error`.

The relay already requires each recipient's `allowedSenders` list and enabled
state. The client additionally requires the recipient's **Secret Stuff → Secret
thing 2** switch. Its menu description is “It's a secret V2 :>”. Turning it on
shows an explicit one-time explanation of remote visual prank permission.
Consent is saved separately for each Minecraft account. Individual requests do
not ask again. Secret Stuff must also remain enabled.

Remote playback **does not send `/limbo`, run commands or disconnect**. It waits
for an open inventory/menu to close, shows the matching screen locally, and
can be dismissed with Escape or its existing button. It does not pause the
world. A world change or revoked permission cancels it. Requests expire after
30 seconds; incoming effects are limited to one per minute. Server-side send
cooldowns and sender allow-lists remain unchanged.

## WSS and private account configuration

The built-in relay is **`wss://relay.struns.top`**. It is set in
`LtrRelayProtocol.ENDPOINT` and cannot be overridden by local configuration.
Old `relay=` entries are ignored. Certificate and hostname validation remain
enabled; authentication tokens are never sent over plaintext WS.

Use **Secret Stuff → Relay settings → Open file**. This creates/opens
`config/uns-ltr-relay.properties` in the Minecraft instance:

```properties
username=YOUR_MINECRAFT_USERNAME
token=YOUR_PRIVATE_RELAY_ACCOUNT_TOKEN
```

Blank username uses the currently logged-in Minecraft name. The username must
match that account and the spelling configured on the relay. Use only the
relay's per-user token, never a Minecraft/Microsoft access token. Tokens are not
bundled into the mod, displayed in its menu, included in status messages or
logged. Do not share this local file or the server's `config.json`.

Configure the account credentials and select **Reload**. The same Node relay
JSON protocol is used through the built-in WSS endpoint. The mod does not change
the relay server or its account token/allowed-sender configuration.

The relay client's reconnect delay backs off from one second to a 30-second
maximum. It also checks idle connections with WebSocket ping/pong, handles
fragmented messages up to 4096 characters, re-authenticates and advertises saved
permission after each reconnect. Stale callbacks from previous connections are
discarded. Minecraft operations and connection-state changes run on the client
thread. Opt-out and account/world changes cannot activate the local sequence.

Headless checks cover timing boundaries, original text/link/ID properties,
remote action isolation, account-scoped consent, real protocol field names,
malformed messages, retry bounds and the prohibition on plaintext token auth.
Live multi-client delivery and the supplied WSS endpoint have not been tested
with real credentials. Private per-account relay credentials are still required.
