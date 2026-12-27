# Running a Server

Previous: [Commands and Permissions](commands.md) | [Home](../../README.en.md) | Next: [Making Add-on Packs](pack-making.md)

RTMR runs on dedicated servers with Fabric, Forge and NeoForge 1.20.1.

## Installation

1. Put RTMR and the required mods into the server's `mods`, the same ones the players use.
2. Put the add-on packs into `resourcepacks/rtm`, enable them with `/rtm packs enable all`, then run `/rtm packs reload`.
3. Give out permissions with `/permit`; see [Commands and Permissions](commands.md#rtm-permissions). If you skip this step, only OPs can drive.

Please use the same version on the server and the clients. The packs have to match too, or players won't see the models.

## Sending packs to players

Asking every player to track down the same version of every pack is a real hassle on a busy server.\
Put the packs into the server's `rtm_server_packs` folder instead, and players can download them right when they join. The server loads them too, so you don't need another copy in `resourcepacks/rtm`.

This is how it goes:

1. A player joins and sees the list of packs, their size, the number of scripts, and the terms of the server and of each pack.
2. The download starts only after they agree, and they can keep playing while it runs.
3. The next time they join, only what has changed is downloaded.

After changing packs, run `/rtm serverpack reload`, and players who are online get the new version too.

### Please respect the terms of the packs

This feature is only a tool for sending files. It doesn't judge whether a pack may be distributed, and it doesn't mean that the author has agreed.

If the author doesn't allow reposting or redistribution, please don't put the pack into `rtm_server_packs`. If the terms aren't clear, ask the author first.\
The server admin decides which packs to put there and is responsible for them. RTMR doesn't provide any packs and doesn't encourage distribution without permission.

Authors put a great deal of time into their packs. Please join us in respecting that.

### Related settings

They're all in the server's `config/rtm.cfg`, in the `ServerPacks` category.

| Setting | Default | Description |
|---|---|---|
| `maxKBpsPerPlayer` | `0` | Highest download speed per player (KB/s). 0 means no limit |
| `maxKBpsTotal` | `0` | Highest speed for all players together |
| `maxDownloads` | `3` | How many players can download at the same time; the others wait in line. 0 means no limit |
| `requiredPacks` | empty | Packs that players can't turn off themselves, separated by commas |
| `consentDocs` | `perPack` | How the terms are shown: `perPack` gives each pack its own page, `list` puts them all on one page |

The server's own terms go into `config/rtmr_server_pack_terms.txt`. Downloads are recorded in `logs/rtmr_server_packs.log`.

## Trains and chunks

A train with a player on board loads the chunks ahead of it in advance. By default, that covers what it will reach in the next 20 seconds.

A train with nobody on board stops where it is once it leaves the loaded area. If you want it to keep running, set "ChunkLoader" to 1–8 in the control panel.\
The higher the number, the heavier the load on the server, so use it with care.

## Converting an old world

A dedicated server doesn't make a backup by itself. Copy the world folder before you start it for the first time.\
For other things to watch out for, see [Converting Old Worlds](world-conversion.md).

## If you'd rather not reveal where trains are

When a player has Distant Horizons, the server tells them where faraway trains are, up to 16384 blocks away.\
If you don't want that, lower `distantHorizonsFarTrainRange` or set it to 0.
