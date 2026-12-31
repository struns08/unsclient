# Forge phone sync

The UNS mod publishes last-observed Forge, craftable material and profile snapshots to the existing relay host over HTTPS. No Hypixel API key is used by either phone app.

## Setup

1. Upload the updated `index.js`, `forge-service.js` and `package.json` from `E:\SB RELAY` to the existing Node server and restart it. Keep the deployed `config.json` and `data/` directory. The existing TLS proxy must forward HTTPS requests as well as WebSocket upgrades to the same Node port.
2. Install the new mod and phone app. Run `/uns forge pair` in Minecraft.
3. Enter your Minecraft name and pairing code in the phone app. Codes work once, expire after ten minutes, and cannot be reused concurrently. An account's new code replaces its previous unused code.
4. Open the Forge in Minecraft. Open storage pages, the Skills menu and HotM to populate other local data, then refresh the phone app.

`/uns forge re-pair` issues another single-use code. It does not revoke phones already paired. `/uns forge unlink` revokes all of the account's phone credentials and disables uploads. These commands are independent from Secret Stuff V2; forge sync cannot execute prank actions or enable prank permissions.

## Forge App dashboard

The `/uns` sidebar has a **Forge App** page immediately below Settings. It shows paired device names and platforms, local pairing times, last-seen times and the last successful upload. Pair and Re-pair issue a single-use code; Copy code copies it without sending it to server chat. Force sync queues a fresh collection of known Forge slots, current material counts, skill XP and Quick Forge data. If an upload is in flight, the fresh request runs after it finishes. Open the Forge in Minecraft first if its slot information has changed, and open Heart of the Mountain to observe the active perk loadout.

Unpair beside a device asks for confirmation and revokes only that phone. Unpair all also confirms before revoking every phone and stopping uploads. The phone app shows the paired Minecraft account and offers a confirmed Unpair action that cancels its local Forge reminders while retaining saved plans and manual materials.

Re-pairing a known installation replaces its old credential rather than duplicating it. Legacy pairings without device metadata appear as "Previously paired phone"; re-pair once with an updated app to register the device name. A PC-side revocation reaches an offline phone on its next refresh, when its cached Forge reminders are cancelled.

## Timing and data limits

Stable Forge changes trigger an upload. Closing The Forge or Heart of the Mountain also forces a fresh Forge, material and profile upload five seconds later, even when the normal change detector would skip it. Reopening either menu cancels that deadline and closing it again starts a new five-second wait. An in-flight upload is allowed to finish first; leaving SkyBlock, changing profiles/worlds or disabling pairing cancels the pending close upload. The known snapshot is also reuploaded every five minutes while the mod is running in SkyBlock, including persisted last-known Forge slots across restarts and lobby changes. An unobserved empty Forge never overwrites known slots. Every upload collects current material and HotM metadata, replaces old fields and receives a new timestamp. Quick Forge uses the API's display-name perk key and active loadout. Network failures retry with a thirty-second delay.

Relay 1.2.1 returns the accepted profile and snapshot timestamp only after saving the upload. The mod checks that receipt before reporting confirmed sync. An older relay can still accept uploads, but the dashboard explicitly labels its response as unverified and asks for the server update. Stale uploads receive HTTP 409 instead of a misleading success. Upload the updated `forge-service.js` and `package.json` from `E:\SB RELAY` and restart the server; existing pairing credentials and data are retained. Neither phone app needs rebuilding for these corrections.

Materials and known skill XP refresh on every upload, including the five-minute cycle, manual sync and delayed menu-close sync. Material counts combine player inventory, sacks and synced storage, replacing a currently open cached backpack or Ender Chest page with its live contents instead of counting both. The cursor stack is counted once. Museum donations, Rift storage and unfinished Forge outputs are excluded from craftable materials. Unseen storage and unavailable skill XP remain unknown; they are not fetched from Hypixel or fabricated.

Forge expiry times are copied directly from the mod, so phone timers do not recalculate them using an assumed perk. Planner estimates use locally known Quick Forge data when available. Missing start times mean an exact duration-progress bar may be unavailable for a relayed job.

The server saves account-scoped snapshots and hashed phone credentials in `data/forge-sync.json`. Pending pairing codes exist only in memory and are invalid after a restart. Keep server configuration and data private. Existing WebSocket messages remain supported on the same server.

Phone timers and scheduled reminders work offline after syncing. New starts, pickups and inventory changes require a mod upload and a phone refresh; mobile background scheduling is best effort. This is not an always-running iOS WebSocket connection or an APNs push service.
