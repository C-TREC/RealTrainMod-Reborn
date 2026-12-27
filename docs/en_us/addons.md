# Add-on Mods

Previous: [FAQ](faq.md) | [Home](../../README.en.md) | Next: [All Settings](config.md)

RTMR is playable on its own. But if you'd like more complete signals, automatic operation or scenery, have a look at these mods.

Most of them are mods that everyone knew well in the 1.7.10 and 1.12.2 days. Trains and track alone aren't enough to move RTM to a new version, so we ported these too, each under its own license.

All the mods below support Fabric and Forge on Minecraft 1.20.1. On a server, both the server and the players need to install them. Download the file that matches your loader and put it into `mods`.\
Please report problems with the ports to their own repositories, not to the original authors.

## Signals and operation

These mods need RTMR and Architectury API installed first.

### ATSAssistMod

Place ground units on the track to build ATC, TASC, ATO and all kinds of train protection systems, so that trains speed up and stop at the platform by themselves.\
It also has IFTTT blocks, which trigger actions when a condition is met.

- Original author: Kaiz_JP
- License: GPL-3.0
- Requires: RTMR 0.3.6-beta or later
- [Download](https://github.com/C-TREC/RTMR-ATSAssistMod/releases) | [About](https://github.com/C-TREC/RTMR-ATSAssistMod#english)

One thing to keep in mind: like the original, it lets any player change the settings of a ground unit, and the JavaScript in IFTTT blocks runs on the server. Please use it on servers you trust.

### SignalControllerMod

A signal controller. It reads what the next signal is showing and decides by itself what this one should show, so you don't have to run a whole lot of wires.

- Original author: masa300
- License: GPL-3.0
- Requires: RTMR 0.3.5-beta or later
- [Download](https://github.com/C-TREC/RTMR-SignalControllerMod/releases) | [About](https://github.com/C-TREC/RTMR-SignalControllerMod#english)

One thing to keep in mind: like the original, it doesn't check permissions when settings are changed, so any player can modify a controller. Please use it on servers you trust.

### WebCTC

Open a browser to see your lines, your trains and the state of your signals. You can even build your own control panel. It really feels like sitting in the control center.

- Original authors: Kaiz_JP, masa0300
- License: AGPL-3.0
- Requires: RTMR 0.3.5-beta or later; the Forge version needs Forge 47.1 or later
- [Download](https://github.com/C-TREC/RTMR-WebCTC/releases) | [About](https://github.com/C-TREC/RTMR-WebCTC#english)

The web page uses port 8080 by default. If you want people outside to be able to connect, please check your server's firewall settings yourself.

## Scenery

These aren't made just for RTMR and work without it. They just happen to be especially handy when you're building a railroad.

### H10BuildingMaterial

A building materials mod by Ha10gen, including addBlocks by MinatoC.C.\
Under the [terms of use](https://sites.google.com/view/h10bm/terms) of the original, this port is published as a modified work. Please read the terms before you use it.

- Requires: Fabric Loader 0.15.11 or later and Fabric API, or Forge 47
- [Download](https://github.com/C-TREC/H10BuildingMaterial-1.20.1/releases) | [About](https://github.com/C-TREC/H10BuildingMaterial-1.20.1#english)

### EkiMod

A station decoration mod by ChAoSUnItY, with platforms, retaining walls, station building materials, lights, barbed wire and a range finder.\
It needs EkiLib by the same author, which adds station nameplates, ticket gates and ticket vendors.

- Original author: ChAoSUnItY
- License: MIT
- Requires: EkiLib 1.0.21 or later and Architectury API; the Fabric version also needs Fabric API
- [EkiMod download](https://github.com/C-TREC/EkiMod-1.20.1/releases) | [EkiMod page](https://github.com/C-TREC/EkiMod-1.20.1#english) | [EkiLib download](https://github.com/C-TREC/EkiLib-1.20.1/releases) | [EkiLib page](https://github.com/C-TREC/EkiLib-1.20.1#english)

This one also follows the original: the station list of EkiLib doesn't check permissions, so any player can add, change or delete stations.

## If your old world already has these blocks

When a world is converted from 1.7.10 or 1.12.2, blocks from ATSAssistMod and SignalControllerMod are kept as placeholders at first. Install the mod they belong to and they're restored, along with their settings. EkiMod blocks in 1.12.2 worlds can be restored too.\
For details, see [Converting Old Worlds](world-conversion.md#mods-that-can-be-restored).

## Making your own

If you'd like to make an add-on mod for RTMR, see [Developing Add-on Mods](addon-dev.md). When it's done, come and tell us on [Discord](https://discord.gg/3qvEsjW64r).
