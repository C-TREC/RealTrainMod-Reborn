# FAQ

Previous: [Converting Old Worlds](world-conversion.md) | [Home](../../README.en.md) | Next: [Add-on Mods](addons.md)

## I put a pack in, but I can't find its models

Packs newly put into `resourcepacks/rtm` are disabled by default. Open the pack manager and enable them.\
Packs in `mods` aren't loaded by default; see [Add-on Packs](packs.md#where-packs-go).

## Models are missing at first and show up a moment later

This is normal. A model isn't built until it's first used; see [Add-on Packs](packs.md#models-appear-a-little-late).\
If it never shows up, check in the pack manager whether it failed to load.

## I can't drive or lay track on a server

RTM has its own permission system. By default, players who aren't OPs can't drive, lay track or edit trains.\
Ask an admin to allow it with `/permit`. For example, this lets everyone drive:

```
/permit add -all driveTrain
```

For the other permissions, see [Commands and Permissions](commands.md#rtm-permissions).

## The track won't build

By default, the two markers can't be more than 64 blocks apart, and the height difference can't be more than 8 blocks. You can change this in the settings.\
On a server, the server's settings decide.

## The Formation Tool won't place the train

Look at the message in chat. The most common reason is that the track is too short, and the message tells you how many meters are missing.\
Placing also needs creative mode or OP permission.

## I want the old train selection screen back

Turn off `newModelScreen` in the settings. It's the very first row of the config screen.

## There's no snow on the track

You'll only see it when there's snow on the ground around the track as well. First, check that `snowOnRoadbed` is turned on in the settings.\
Snow doesn't settle in tunnels, under roofs, on bridges with an open deck or on paved track.

## I'm running out of memory

First make sure `lazyModelConstruct` and `releaseIdleModelGeometry` are on, then lower `idleModelUnloadMinutes`.\
Disabling the packs you don't use in the pack manager also helps a lot.

## The picture flickers or looks broken

Please update to the latest version first. If it's still the same, enter `/rtmrender all off` to turn off all drawing optimizations for now.\
If that fixes it, the problem is most likely on our side. Please report what happened, along with the shader pack and graphics card you use.\
The optimizations come back when you restart the game.

## A pack's script has errors

First try changing `scriptingMode` to `use-rtm-normal` and restart the game.\
That runs scripts the same way RTM does and uses a bit more memory. If it fixes the problem, please let us know which pack it was.

## Does it work on versions other than 1.20.1?

For now, only 1.20.1 is supported, because it's a fairly stable version with plenty of mods.\
We do plan to port it to other versions later, but there's no date yet.

## How can my old scripts tell whether they're running on RTMR?

`RTMCore.VERSION` is the same as in 1.12.2, so old scripts aren't affected.\
To check, read `tw.com.c_trec.rtmr.RTMR.VERSION`.

## How do I report a problem?

Either [Issues](https://github.com/C-TREC/RealTrainMod-Reborn/issues) or [Discord](https://discord.gg/3qvEsjW64r) is fine. Including these helps us find the cause faster:

- Your RTMR version, and whether you use Fabric or Forge
- What you did and what happened; a screenshot or video is even better
- The names of the packs involved
- `logs/latest.log`, and if the game crashed, the crash report from `crash-reports` as well
