# Compatibility and Known Issues

Previous: [Developing Add-on Mods](addon-dev.md) | [Home](../../README.en.md) | Next: [License, Credits and Building](license.md)

## Mods we've used it with

These are the versions we actually ran together with RTMR during development. Other versions usually work fine too.

| Mod | Version |
|---|---|
| Mod Menu | 7.2.2 |
| JEI / REI | 15.20.0.106 / 12.1.785 |
| Patchouli | 1.20.1-84.1 |
| Sodium | 0.5.13 |

Shaders with Iris (Fabric) and Oculus (Forge) work as well.

## Can't be used together

- VulkanMod, and other mods that replace OpenGL. RTM draws with OpenGL directly, so there's no way around this.

## Worth knowing

- Chisel Reborn can't restore the Chisel blocks of old worlds. Please use Chisel Modern instead
- RTM trains can't run on MTR track

## macOS

It runs, but we haven't tested it enough.\
OpenGL on macOS is older, so another way of merging draws is used there. The picture is the same.

## Known issues

- The far view of Distant Horizons doesn't show the snow on the track
- Turntables aren't covered by the deep snow of a thunderstorm
- While a model is still being built in the background, rain and snow may fall into the car for a short while
- Models appear a little late the first time. This saves memory and can be [turned off](packs.md#models-appear-a-little-late)

If you find something that isn't listed here, please tell us in [Issues](https://github.com/C-TREC/RealTrainMod-Reborn/issues).
