# Converting Old Worlds

Previous: [Controls and Keys](controls.md) | [Home](../../README.en.md) | Next: [FAQ](faq.md)

That map you may have put away long ago can now be opened again in 1.20.1.\
In RTM worlds from 1.7.10 and 1.12.2, the track, signals, decorations and trains are all converted automatically.

## Back up first

We'll keep repeating this: **always make a copy of your world first.**

Converted chunks can't be changed back to the old format, and the world can no longer be opened with 1.7.10 or 1.12.2.\
In single player, the game asks whether you want a backup before converting. A dedicated server doesn't, so please make the copy yourself.

## Steps

1. Copy the whole world folder.
2. Put the copy into `saves`, or into the server's folder if it's for a server.
3. Install the add-on packs the old world used.
4. If you want to keep blocks from other mods, install the matching 1.20.1 mods first (see below).
5. Open the world.

The conversion happens as chunks load, wherever you go, so places are a bit slow the first time you pass through.

## What things turn into

| Before | After |
|---|---|
| RTM track, signals, decorations and trains | Converted directly |
| Vanilla blocks | The matching 1.20.1 blocks |
| UpToDate blocks and items | The matching vanilla blocks and items |
| Blocks, items and entities from other mods | Kept as placeholders for now; no data is deleted |

1.12.2 worlds that used JustEnoughIDs can be converted too.

Placeholders look a bit different, but all of the original data is still there. If you install the matching mod later, there's a chance they can be restored.

## Mods that can be restored

Once the 1.20.1 version is installed, blocks from these mods are restored automatically:

- Chisels & Bits
- Chisel: please install [Chisel Modern](https://www.curseforge.com/minecraft/mc-mods/chisel-modern). Chisel Reborn uses different block names and can't be matched
- ForgeMultipart, ProjectRed
- ChickenChunks
- Eki Mod (1.12.2)
- SignalControllerMod
- ATSAssistMod

For blocks of other mods you do not have to write a mapping from scratch. When you open a converted world, RTMR lists every block that has no counterpart yet in `config/rtm_legacy_mappings/remaining_blocks.json`. Each entry comes with the number of blocks and the position of one of them, so you can go and see what it used to be:

```json
{"from": "stationsMod:NotoMod.ticketMachine@5", "block": "", "count": 1, "at": "minecraft:overworld 469 4 -5555", ...}
```

Write the 1.20.1 block between the quotes after `"block"`, for example `minecraft:stone` or `minecraft:oak_stairs[facing=east]`. Entries left empty stay as they are.\
Then apply it with `/rtm legacy reload`, and use `/rtm legacy restore` to replace the blocks in chunks that are not loaded. Later the list only gains new blocks; what you filled in is never changed.

If the old and new names are exactly the same, you can also turn on `autoRestoreSameName` in the settings.

To find out which placeholders are left, use `/rtm legacy scan`. The full list is written to `rtm_legacy/scan.tsv` in the world folder.

## If something looks wrong after the conversion

Please don't go on building on it. Tell us what happened, which version the world came from, and send us `logs/latest.log`. Once it's fixed, convert again from the original save you kept.\
That's why we keep telling you to back up.

Earlier versions had these problems. After updating, please convert again from the original save:

- Before 0.3.9-beta: in some worlds, concrete and some other blocks turned into air
- Before 0.3.9-beta hotfix 1: in worlds that used JustEnoughIDs, blocks turned into other blocks

Also, before 0.3.10-beta, scaffolds and stairs that had never been painted turned black. You don't need to convert again for that one; they recover once the server is updated.
