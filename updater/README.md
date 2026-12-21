# UNS Updater Fabric mod

This is a separate client-side Fabric mod. Put `uns-updater-0.1.4.jar` in the instance `mods` folder; it runs in any launcher that loads Fabric.

After the first connection to Hypixel, it silently checks the public latest release at `struns08/unsclient`, then checks every 5 minutes while connected. When it finds a newer release, it notifies once for that version; run `/unsupdate` to download and stage it. The updater verifies GitHub's SHA-256 digest and the downloaded mod ID/version. A helper waits for Minecraft to close before installing it, renames the new file to `uns-<version>.jar`, and removes old UNS JARs from that instance. Restart to load the new version. It repeats the restart reminder every 60 seconds until the game is restarted. If UNS is missing, the command installs it into the current instance's `mods` folder.

When already up to date, it says so only once per game session, on the first Hypixel connection. Chat messages use distinct colors for status, update prompts, restart reminders, and errors, with the `[UNS]` prefix matching the main mod. The updater itself must be installed manually once. You can attach `uns-updater-0.1.4.jar` as an additional asset on the GitHub release. To publish an UNS update, tag the public release as `v<version>` and upload the matching asset named `uns-<version>.jar`.
