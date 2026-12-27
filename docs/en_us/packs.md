# Add-on Packs

Previous: [Installing and Updating](install.md) | [Home](../../README.en.md) | Next: [Features](features.md)

Trains, track, signals, signboards: almost everything you see in RTM comes from add-on packs.\
RTMR itself only includes RTM's built-in models. For other packs, go to each author's download page, and please follow their terms.

## Do old packs work?

Most of them do. Packs for 1.7.10 and 1.12.2 can be used without changes, scripts included.

Of course, we can't promise that every single one is free of problems. There are simply too many packs out there.\
If one doesn't work, please send us the name of the pack together with `logs/latest.log`.

## Where packs go

Packs used to go into `mods` along with the mods, so adding or removing one meant closing the game completely.\
By default, RTMR uses a new location:

```
resourcepacks/rtm/
```

A zip, a jar or an unpacked folder all work. There's no need to extract archives.

If you're used to keeping them in `mods`, that's fine too: just set `packLoadMode` to `mods` in the settings.\
Every pack in `mods` then loads, and they can't be switched on or off one by one. If you want to go back to the new location, there's a button for it in the pack manager.

## The pack manager

You can open it from any of these:

- "RTM Packs" at the top left of the pause menu
- The button at the top right of the title screen
- "RTM ModelPackManager" in the key binds (unbound by default)

It works like the vanilla resource pack screen: enable packs, disable them, change their order. The higher a pack is, the higher its priority. Press "Done" and the packs reload on the spot, without restarting the game.\
If a model failed to load, you can find that out here too.

If something doesn't seem to have updated after you edited a pack, press "Full Reload".

## On a server

A server can send its packs to players. When you join one that does, you first see a list of the packs, their file sizes and their terms of use. The download starts only after you agree, and you can keep playing while you wait.

One thing to keep in mind: the scripts in the packs run on your computer. Please agree only on servers you trust.\
If you don't want to receive packs, turn off `useServerPacks` in the settings. You just won't see the models that only that server has.

## Models appear a little late

This is normal. To save memory, a model is built in the background the first time something nearby uses it, nearest first. So when you've just entered a world, you'll see trains pop up one after another.

If you have plenty of memory and want everything ready from the start, you can turn off `lazyModelConstruct`. The price is a longer loading time and more memory used.
