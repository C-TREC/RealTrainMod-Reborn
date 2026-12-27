# Making Add-on Packs

Previous: [Running a Server](server.md) | [Home](../../README.en.md) | Next: [Developing Add-on Mods](addon-dev.md)

This page is for pack authors.

Everything you wrote for 1.7.10 and 1.12.2 still works, and packs that are already out don't need to be redone for RTMR.\
Below are the things RTMR adds, and a few things we'd like you to know.

## Adding your own icon

Put a `pack.png` at the top level of your pack and the pack manager will show it, just like with a resource pack.

Once you have a lot of packs installed, it's really hard to find one by its file name alone. So we'd be glad if you could add this picture the next time you update.

## Including your terms of use

Before a server sends a pack, the documents inside the pack are shown to the player.\
Please put your `readme.txt`, `readme.md` or terms next to `assets` or higher up. Saying clearly whether the pack may be reposted or put on a server is better for everyone.

## Blockbench models

A `.bbmodel` can be used directly as a model, with no conversion. Both cubes and meshes are supported.\
Groups become parts. Scripts can turn them around the group's pivot, and can also play the animations, sounds and particles you made in Blockbench.

For how to write it, see [Blockbench Models](../BBModel.md#english).

## Signals for the signal flags

Packs can add their own signals to the flag wheel. The movements are made in Blockbench as well.\
For a tutorial, an example and a template, see [Hand Signals for the Signal Flags](../SignalFlags.md#english).

## Scripts

Old class names, as well as SRG and MCP member names, are mapped automatically, so old scripts don't need changes.

For the classes and methods you can use, see the [RTM JavaScript API Reference](https://github.com/C-TREC/RTM-JS-API-Reference). It was put together from 1.7.10 and 1.12.2.

To check whether a script is running on RTMR, read `tw.com.c_trec.rtmr.RTMR.VERSION`. For compatibility, `RTMCore.VERSION` stays the same as in 1.12.2.

The scripts of some 1.7.10 packs check whether they're running on KaizPatchX. If a pack needs it, you can choose this pack by pack on the "KaizPatchX compatibility" screen in the settings.

When a script fails, the game doesn't crash. It skips that model and writes it to the log once.\
If a model doesn't show up, the first thing to do is look at `logs/latest.log`.

### ES6 syntax you can use

RTMR includes the Nashorn script engine, which supports only part of ES6, so not everything will work.

These work:

- `let`, `const`
- Arrow functions, default parameters
- Template literals
- `for...of`
- `Map`, `Set`, `WeakMap`, `Symbol`
- Shorthand properties, shorthand methods and computed property names in objects

These don't:

- `class`
- Destructuring
- Spread (`...`) and rest parameters
- Generators, `Promise`, `Proxy`, `import`
- Newly added functions such as `Object.assign`, `Array.from`, `find` and `fill` on arrays, `includes` on strings, `Math.sign` and `Math.trunc`

Inside an arrow function, `this` sometimes has no value. If you need it, write `var self = this;` outside first and then use `self`.

If your pack should also work on 1.7.10 or 1.12.2, we still suggest sticking to the original way of writing.

## Making models run more smoothly

A model that hasn't changed reuses what was drawn last time and doesn't run its script every frame.\
If a script reads the time, the camera position or the tick, it counts as always changing and has to run again every frame. Reading those only when something is really being animated helps performance a lot.

For the same reason, please don't measure time by how often a script has run.

## When you're testing

After changing files, press "Done" in the pack manager and they're loaded again without restarting the game. If you only changed textures, it's even faster.\
If something doesn't seem to have updated, use "Full Reload".

## Automatic control

To have a script control how a train accelerates and brakes, see [Developing Add-on Mods](addon-dev.md#automatic-train-control).
