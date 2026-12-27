# RealTrainMod:Reborn

[繁體中文](README.md) | [日本語](README.ja.md) | English

RealTrainMod (RTM) first appeared in 2013.\
Detailed models, add-on packs that could be almost anything, and a driving experience all of its own: even by today's standards, very few mods can compare.

But all this time, RTM has stayed on 1.7.10 and 1.12.2, two versions whose glory days are behind them.

The word "Reborn" stands for what we hope for this mod.\
RealTrainMod:Reborn (RTMR for short) brings RTM to Minecraft 1.20.1. We hope it can shine again on a modern version, and that the maps and add-on packs you put away long ago can be put to use once more.

[Download](https://github.com/C-TREC/RealTrainMod-Reborn/releases) | [Official website](https://www.rtm-reborn.com/en/home) | [Discord](https://discord.gg/3qvEsjW64r) | [Report a problem](https://github.com/C-TREC/RealTrainMod-Reborn/issues)

## What is this?

RTMR is an unofficial port of RTM. It's based on AppleExtended (1.12.2) and brings in features from KaizPatchX (1.7.10) and fixRTM. It is distributed with the permission of NGT-5479, the original author.

What we care about most is compatibility. Most 1.7.10 and 1.12.2 add-on packs, scripts included, work as they are, with no changes. Old RTM worlds can be converted too, so you can keep building in them.

On top of that, we made a few things that weren't there before:

- A pack manager that adds and removes add-on packs without restarting the game
- A Formation Tool that puts together a whole train on one screen
- Animated red and green signal flags
- A train selection screen with search and a 3D preview
- Direct use of Blockbench models and animations
- Track that gathers snow, and trains that whirl it up as they pass
- Servers that can send their add-on packs to players

We also put a lot of work into optimization. The more packs you have installed, the more you'll notice it. The story is in [About Optimization](docs/en_us/performance.md).\
For a closer look at each feature, see [Features](docs/en_us/features.md).

## Before you start

RTMR is still in beta and we're still fixing problems, so there are three things we'd like you to know first.

1. Please back up first. A converted world can't be changed back, so always make a copy before you open it.
2. Use the same version on the server and the clients whenever you can. When both have to be updated together, the release notes will say so.
3. If you run into a problem, report it [here](https://github.com/C-TREC/RealTrainMod-Reborn/issues) or on Discord. Please don't take it to the authors of RTM, AppleExtended or KaizPatchX.

## Installation

You need Minecraft 1.20.1 and Java 17 or later. Both Fabric and Forge are supported, and NeoForge 1.20.1 works too.

| Loader | Required mods |
|---|---|
| Fabric | [Fabric API](https://modrinth.com/mod/fabric-api), [Architectury API](https://modrinth.com/mod/architectury-api), [Fabric Language Kotlin](https://modrinth.com/mod/fabric-language-kotlin) |
| Forge / NeoForge | [Architectury API](https://modrinth.com/mod/architectury-api), [Kotlin for Forge](https://modrinth.com/mod/kotlin-for-forge) |

Put RTMR and the required mods into `mods`, put your add-on packs into `resourcepacks/rtm`, then enable the packs in the in-game pack manager. That's all.\
If you're not sure which jar to download, pick `rtmr-universal`.

For the versions of the required mods and how to update, see [Installing and Updating](docs/en_us/install.md).

## Documentation

There's quite a lot we wanted to write down. On a single page it would be hard to find anything, so we split it into chapters.

Worth a look before you play:

1. [Installing and Updating](docs/en_us/install.md)
2. [Add-on Packs](docs/en_us/packs.md)
3. [Features](docs/en_us/features.md)
4. [About Optimization](docs/en_us/performance.md)
5. [Controls and Keys](docs/en_us/controls.md)
6. [Converting Old Worlds](docs/en_us/world-conversion.md)
7. [FAQ](docs/en_us/faq.md)
8. [Add-on Mods](docs/en_us/addons.md)

Not needed every day, but here when you do need them:

9. [All Settings](docs/en_us/config.md)
10. [Commands and Permissions](docs/en_us/commands.md)
11. [Running a Server](docs/en_us/server.md)
12. [Making Add-on Packs](docs/en_us/pack-making.md)
13. [Developing Add-on Mods](docs/en_us/addon-dev.md)
14. [Compatibility and Known Issues](docs/en_us/compatibility.md)
15. [License, Credits and Building](docs/en_us/license.md)

## License

The changes made by RTMR are released under the GNU LGPL 3.0 (with the Original RTM Author Exception). The code and resources of RTM itself belong to NGT-5479 and are distributed with permission.\
Before you redistribute RTMR, put it in a modpack or modify it, please read the [license page](docs/en_us/license.md).

## Finally

Thank you to NGT-5479 for creating RTM, and to Applepie, Kaiz_JP and anatawa12 for keeping it going to this day. Thank you as well to all the pack authors, and to everyone who has supported us and helped with testing along the way.\
Without you, there would have been no rebirth.

Have fun!
