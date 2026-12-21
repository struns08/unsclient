# UNS Discord IRC relay

> The Discord IRC client feature is disabled in UNS 0.22.26 and later. The relay files below are retained for reference but do not connect to current mod builds.

This folder contains a Node.js service for the mod's two-way Discord chat relay. The Discord bot token and webhook URL stay on Pterodactyl; do not put them in the mod JAR or send them to anyone. Each Minecraft account needs its own one-time invite code, issued separately from the JAR.

## Requirements

- Node.js 20.6 or newer
- A Discord bot added to the target server
- A Discord webhook for the channel that receives Minecraft messages
- A public **WSS** URL for the relay. Do not send access credentials over plain `ws://`.

## Discord setup

1. Create an application and bot in the Discord Developer Portal.
2. Enable **Message Content Intent** on the Bot page.
3. Invite it to the target server with permission to view the channel and read message history. The webhook sends Minecraft messages.
4. Create a webhook in the target channel and keep its URL private.
5. Copy the target channel ID with Discord Developer Mode enabled.

## Pterodactyl setup

1. Create a server using a Node.js egg (Node.js 20.6+).
2. Upload the contents of this `IRC` folder into the server's root directory.
3. Allocate a port and set the server's `PORT` variable to that allocation.
4. Set these environment variables in the panel:
   - `DISCORD_BOT_TOKEN`: the bot token from the Developer Portal.
   - `DISCORD_CHANNEL_ID`: the target channel ID.
   - `DISCORD_WEBHOOK_URL`: the webhook URL for that same channel.
5. Use `npm install --omit=dev && node index.js` as the startup command, or the equivalent command supported by your egg.
6. Put the service behind a TLS-enabled reverse proxy/tunnel and use its `wss://` address for the mod. A raw Pterodactyl allocation is not automatically encrypted. The WebSocket path is `/ws`; `GET /health` checks service status.
7. Generate one invite per user on a trusted computer with Node.js: `node issue-invites.js 5`. This creates or updates `pairing-codes.json` with only code hashes and prints five private codes. Upload that JSON file to the server root, then give one code privately to each user. If adding codes later, download the existing JSON first, run the generator against it, and upload the updated file.

The bot reads human messages from the configured channel. Bot and webhook messages are ignored to prevent loops. Pairing codes are single-use and bound to the first Minecraft UUID that redeems them.

## Minecraft setup

1. Start Minecraft and enable **Discord IRC** under `/uns`.
2. The mod creates `config/uns-irc.json` in the active instance directory. Set its relay URL and leave `accessKey` and `inviteCode` blank:

   ```json
   {
     "relayUrl": "wss://your-relay-host.example/ws",
     "accessKey": "",
     "inviteCode": ""
   }
   ```

3. Run `/uns irc pair <your-private-code>`. The mod redeems the code and stores that account's access key locally.
4. Use `/uns irc <message>` to post to Discord. Discord messages appear only in local Minecraft chat as `§5UNS IRC >> §6(username)§f: §f(message)`.

Discord posts use the Minecraft name and a head avatar for the player who sent the message. To revoke a paired account, remove its entry from `authorized-clients.json`; the relay checks authorization for each sent message.
