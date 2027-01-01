# Storage Preview names — 0.24.80

Enable **General → Storage Preview → Custom storage names** (the setting defaults on;
the existing Storage Preview module keeps its previous enabled/disabled state).

In **Storage**, hover a backpack or Ender Chest page and press **R**, or hover it and
click **Rename** in the Storage header. Inside an opened storage page, **R** also opens
the name box. **Save** keeps the name; **Reset** or a blank name restores the original.
**Escape** cancels the edit and leaves the underlying container open.

Names appear in storage entry tooltips, preview headings, opened-page titles and ME
Terminal location lists. The original page identity remains in tooltips and location
labels. Search can find items by their storage alias. Backpack and Ender Chest opening
commands still use the original slot/page number.

Names follow the storage **slot/page**, not a movable backpack item. They are stored
locally, separated by Minecraft account, SkyBlock profile and storage type. Rift Ender
Chest names are separate from normal Ender Chest names. Disabling custom names hides
them without deleting them. Resetting the module's options also preserves saved names.

The editor is drawn within the existing container: it doesn't replace the screen or
send a server close-container command. While editing, keyboard input and mouse clicks
are consumed before vanilla inventory interactions; typing `e` cannot close the chest.
No item stacks, original menu titles, synced storage contents or server data are changed.

## Validation

Rule checks cover server entry/title matching, invalid pages, account/profile/type
separation, Unicode labels, property-file persistence and duplicate aliases. Compilation
checks the existing 26.3 Minecraft/Fabric APIs. An in-game UI check is still required.
