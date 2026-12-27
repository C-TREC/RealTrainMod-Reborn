# Installing and Updating

[Home](../../README.en.md) | Next: [Add-on Packs](packs.md)

## What you need

Minecraft 1.20.1, Java 17 or later, and one of the loaders below.

Fabric:

| Mod | Version |
|---|---|
| Fabric Loader | 0.15 or later |
| [Fabric API](https://modrinth.com/mod/fabric-api) | 0.92.3+1.20.1 or later |
| [Architectury API](https://modrinth.com/mod/architectury-api) (Fabric) | 9.2.14 or later |
| [Fabric Language Kotlin](https://modrinth.com/mod/fabric-language-kotlin) | 1.10.17+kotlin.1.9.22 or later |

Forge or NeoForge:

| Mod | Version |
|---|---|
| Forge | 47 or later, or NeoForge 1.20.1 |
| [Architectury API](https://modrinth.com/mod/architectury-api) (Forge) | 9.2.14 or later |
| [Kotlin for Forge](https://modrinth.com/mod/kotlin-for-forge) | 4.10 or later (4.x) |

## Which jar to download

Every version on the [download page](https://github.com/C-TREC/RealTrainMod-Reborn/releases) comes as three files. The contents are the same; only the loader differs.

| File | For |
|---|---|
| `rtmr-universal-1201-<version>.jar` | Fabric, Forge and NeoForge |
| `rtmr-fabric-1201-<version>.jar` | Fabric |
| `rtmr-forge-1201-<version>.jar` | Forge, NeoForge |

If you'd rather not think about it, just take `rtmr-universal`. The file is only slightly larger.\
Install only one of the three. Put in more than one and they'll fight each other.

With `rtmr-universal`, the Forge mod list shows an extra entry called "RealTrainMod: Junction". All it does is load RTMR, so there's nothing to worry about.

## Steps

1. Install the loader and run the game once.
2. Put RTMR and the required mods into the `mods` folder.
3. Put your add-on packs into the `resourcepacks/rtm` folder. If it isn't there, create it.
4. Start the game, open the pack manager, enable the packs you want and press "Done".

The fourth step is easy to miss. Newly added packs are disabled by default; see [Add-on Packs](packs.md) for details.

## Updating

Remove the old jar first, then put in the new one. You don't need to touch your settings, packs or worlds.

We still suggest backing up your world before you update. This is a beta, after all.\
If you play on a server: when the server and the players have to update together, it's stated at the top of the [release notes](https://github.com/C-TREC/RealTrainMod-Reborn/releases).

## Mods that go well with it

None of these are required, but they make things more convenient.

| Mod | What it's for |
|---|---|
| [Mod Menu](https://modrinth.com/mod/modmenu) (Fabric) | Opens the RTM config screen from the mod list. Forge already has a "Config" button and doesn't need it |
| [JEI](https://modrinth.com/mod/jei) or [REI](https://modrinth.com/mod/rei) | Shows the recipes of the RTM workbenches |
| [Patchouli](https://modrinth.com/mod/patchouli) | The in-game RTM Guide, which takes you from your first steel ingot to laying track and setting up signals |
| [Distant Horizons](https://modrinth.com/mod/distanthorizons) | Shows track and moving trains in the far view |
| [Sodium](https://modrinth.com/mod/sodium), [Iris](https://modrinth.com/mod/iris), [Lithium](https://modrinth.com/mod/lithium) (Fabric) | Safe to use together with RTMR |

For mods that can't be used together with RTMR, see [Compatibility and Known Issues](compatibility.md).
