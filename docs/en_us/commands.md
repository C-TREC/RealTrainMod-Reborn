# Commands and Permissions

Previous: [All Settings](config.md) | [Home](../../README.en.md) | Next: [Running a Server](server.md)

"Level" means the vanilla OP level. 0 means everyone can use it.

## Trains

These commands need level 2.

| Command | What it does |
|---|---|
| `/rtm door <0-3>` | Opens or closes the doors of all trains within 16 blocks |
| `/rtm pan <0 or 1>` | Raises or lowers the pantographs of all trains within 16 blocks |
| `/rtm speed <value>` | Sets the speed of all trains within 16 blocks (km/h) |
| `/rtm drf` | Removes the whole train you're riding |
| `/rtm dat` | Removes every loaded train in the world you're in. Use with care |
| `/rtm summon <type> <model> <x> <y> <z>` | Places a train on the track |
| `/rtm dismount` | Forces you off the train |
| `/rtm flyspeed <0.1-10>` | Changes your own flying speed |
| `/mctrl <target> <command> <value>` | Controls trains and cannons. `/mctrl help` shows how to use it |

`drf` and `dat` can also be written as `delRidingFormation` and `delAllTrain`.

## Add-on packs

| Command | Level | What it does |
|---|---|---|
| `/rtm packs` | 2 | Shows the load state, counts and errors |
| `/rtm packs list` | 2 | Lists the packs |
| `/rtm packs enable <name>`, `disable <name>` | 2 | Enables or disables a pack; use `all` as the name for every pack |
| `/rtm packs reload` | 2 | Reloads the packs; add `full` for a full reload |
| `/rtm serverpack reload` | 3 | Reads `rtm_server_packs` again and sends it to the players online |
| `/rtm serverpack enable <name>`, `disable <name>` | 3 | Turns a server pack on or off |

After `enable` or `disable` you need to run `reload` for it to take effect. `serverpack` reloads by itself.

## Old worlds

These need level 4.

| Command | What it does |
|---|---|
| `/rtm legacy scan` | Counts the placeholders that are left and shows which can be restored now, and updates the list of blocks to fill in |
| `/rtm legacy restore [mod]` | Restores the placeholders that can be restored right away. The affected files are backed up automatically first |
| `/rtm legacy reload` | Reads the mappings again |
| `/rtm legacy redo chiselsandbits` | Restores again the chiseled blocks that 0.0.20-alpha converted wrongly |

## For everyone

| Command | What it does |
|---|---|
| `/rtm driverheight [1.7.10 or 1.12.2]` | Shows or changes your own driver's seat height |
| `/rtmrender` | Turns your own drawing optimizations on or off, see [All Settings](config.md#tracking-down-display-problems) |
| `/trec` | Starts or stops recording how you drive |
| `/usage` | Shows how to use the item in your hand or the vehicle you're riding |
| `/mcte minesweeper` | As for what this is, try it and you'll see |

`/mcte clear` and `/mcte tp` need level 2.

## RTM permissions

Besides OP levels, RTM has its own set of permissions. **On a server, players who aren't OPs can't do anything by default**, not even drive, so be sure to set this up before you open it for everyone.

| Permission | What it allows |
|---|---|
| `driveTrain` | Driving trains |
| `editVehicle` | Placing and editing trains |
| `editRail` | Laying and editing track |
| `editOrnament` | Editing decorations, signals and so on |
| `changeModel` | Changing models |
| `useGun`, `useCannon`, `useRazer` | Using guns, cannons and lasers |
| `fixrtm.all_permit` | All of the above |

Set them with `/permit`, which needs level 3:

```
/permit add PlayerName driveTrain
/permit add -all driveTrain
/permit remove PlayerName driveTrain
/permit list
```

`-all` means every player.

To forbid something for one person only, put `negative.` in front. It overrides every other setting, and applies even to OPs:

```
/permit add PlayerName negative.editRail
```

There's also `/protect <code>` (level 3), which gives you a protection key for locking track and other equipment.
