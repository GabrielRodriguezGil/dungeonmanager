# dungeonManager

A Fabric 1.20.1 server-side dungeon manager focused on compatibility and multiplayer stability. The mod stores dungeon definitions and spawn points on the server, supports basic command-based creation and inspection, and exposes a lightweight client GUI for opening the management screen.

## Features

- Creation of rectangular dungeon bounds through `/dungeon pos1` and `/dungeon pos2`.
- `/dungeon create <name>` to register a dungeon.
- `/dungeon list`, `/dungeon info <name>`, and `/dungeon delete <name>` to manage saved data.
- Per-dungeon spawn creation via `/dungeon spawn add <dungeon> <spawnId> <entityId>`.
- Spawn toggling and listing for active server-side logic.
- Spawn points wait until all living entities they created have died before starting another spawn cycle. Spawn ownership tags and entity IDs persist with the dungeon data, loaded entities restore tracking after chunk reloads, and stale tracking is reconciled against loaded chunks so deaths during world loading do not permanently block a spawn.
- Spawn retry deadlines are reset when the world loads because server tick counts restart with each server process; this avoids carrying an old absolute tick deadline across a relog.
- Spawn tracking data is saved while the entities' chunk unloads, so unloading a dungeon does not reset its active spawn state.
- Data persistence in the world save directory as `dungeon_manager.json`.
- A server-synced management GUI accessible with the `G` key.

## Commands

- `/dungeon pos1` or `/dungeon pos1 <x> <y> <z>`
- `/dungeon pos2` or `/dungeon pos2 <x> <y> <z>`
- `/dungeon create <name>`
- `/dungeon list`
- `/dungeon info <name>`
- `/dungeon delete <name>`
- `/dungeon spawn add <dungeon> <spawnId> <entityId>`
- `/dungeon spawn list <dungeon>`
- `/dungeon spawn toggle <dungeon> <spawnId>`
- `/dungeon spawn remove <dungeon> <spawnId>`

## Notes

The GUI can select/create/delete dungeons, set selection corners at the player's position or at entered coordinates, inspect dungeon bounds, add/update/toggle/remove spawns, and scroll through server-provided dungeon and spawn lists. The `Here` button fills the spawn coordinates with the player's current position. The `Spawn highlights` button toggles pulsing outlines around the selected dungeon's spawn blocks in the current dimension. Spawn edits are validated and applied by the server; GUI management requires operator permission level 2, matching the commands.

The GUI requires the mod on the client as well as the Fabric server. The server remains authoritative and sends dungeon data to the client when the GUI opens or refreshes. The mod avoids mixins by relying on Fabric APIs, lifecycle events, and normal command registration.

## License

This project is available under the CC0 license. Feel free to learn from it and incorporate it in your own projects.
