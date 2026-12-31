# All Settings

Previous: [Add-on Mods](addons.md) | [Home](../../README.en.md) | Next: [Commands and Permissions](commands.md)

The short version first: the defaults are what we recommend, and you normally don't need to change anything.\
This page is for people who want to adjust things or are tracking down a problem.

## Where to change them

- Fabric: install Mod Menu and open the RTM settings from the mod list
- Forge: use the "Config" button in the mod list
- While playing: bind the "RTM Settings" key, which is unbound by default

The options are sorted into groups on the left of the screen. Click one to see only its options. The options of fixRTM and AppleExtended have a group each. The box at the top right searches the names and descriptions of all options. Ctrl+F works too. Point at an option for its description, and hold Shift for more detail.\
Options marked with * need a restart. Options that aren't on the screen can be edited directly in the files in the `config` folder:

| File | Contents |
|---|---|
| `rtm.cfg` | Settings of RTM and RTMR |
| `fix-rtm.cfg` | Settings of fixRTM |
| `appleextended.cfg` | Settings of AppleExtended |

"Side" in the tables below is who decides. Player means it only affects you; server means the server's setting applies; each means the player and the server each use their own.

## Changed most often

| Setting | Default | Side | Description |
|---|---|---|---|
| `newModelScreen` | `true` | Player | Uses the new train selection screen. Off uses RTM's original one |
| `snowOnRoadbed` | `true` | Player | Snow on the track, and snow spray |
| `snowFadeDistance` | `3` | Player | Over how many blocks the snow thins out where it meets bare track, 0–16. 0 gives a hard edge |
| `driverHeight` | `1.12.2` | Player | Height of the driver's seat. Can be changed to `1.7.10` |
| `dismountInPlace` | `true` | Server | You stay where you were when you get off. Off moves you beside the car |
| `GeneratingDistance` | `64` | Server | The longest distance for laying track. No more than 256 is recommended |
| `GeneratingHeight` | `8` | Server | The largest height difference for laying track. No more than 256 is recommended |

## Packs and memory

| Setting | Default | Side | Description |
|---|---|---|---|
| `packLoadMode` | `resourcepacks` | Each | Where packs are kept: `resourcepacks` is `resourcepacks/rtm`, `mods` is the `mods` folder |
| `lazyModelConstruct` | `true` | Player | Builds a model only when it's first used. When off, loading takes longer and uses more memory |
| `idleModelUnloadMinutes` | `10` | Player | Models not used for this many minutes are dropped from memory, at most 1440. 0 keeps them all |
| `releaseIdleModelGeometry` | `true` | Player | Moves shape data that isn't needed for now to temporary files in `rtm-cache` |
| `preloadTextures` | `false` | Player | Prepares every texture while loading. Uses more video memory |
| `modelPackLoadSpeed` | `2` | Each | How much of the processor to use while loading. 0 is the original method, 1 a single thread, 2 a third of the processor, 3 all of it. 3 is the fastest, but the computer is slow while loading |
| `scriptingMode` | `use-default` | Each | How scripts are run. Needs a restart; see below |
| `cachedPolygonModelEnabled` | `true` | Each | Caches models that have been read, so the next start is faster |
| `kaizPatchXPersonaPacks` | `E259-1.7.10*` | Server | Which packs are treated as if they were running on KaizPatchX |
| `dummyModelPackEnabled` | `true` | Each | Uses fixRTM's stand-in model for missing models |

`scriptingMode` can be one of these:

- `use-default`: currently the same as `better-with-nashorn`
- `better-with-nashorn`: scripts share an engine, which uses less memory and loads faster
- `use-rtm-normal`: same as RTM, one engine per script. Worth a try when a pack doesn't work
- `cache-with-sai`: uses the least memory and loads fastest, but scripts that draw run 2 to 3 times slower and some packs don't work

## Trains

| Setting | Default | Side | Description |
|---|---|---|---|
| `jumpDoorKeys` | `true` | Player | Opens and closes the doors with jump + A / D |
| `notchRepeatInterval` | `1` | Player | How many ticks between notches while the key is held, 1–20 |
| `trainControllerButtons` | (see [Controls and Keys](controls.md#driving-with-a-controller)) | Player | What the controller's buttons do. Change them with "Configure…" on the config screen |
| `showControlSource` | `true` | Player | Shows who is in control on the screen when an automatic system steps in |
| `controlSourceDetail` | `decimal` | Player | How a value between two notches is shown: `decimal`, `steps`, `percent`, `none` |
| `driverOverridesAuto` | `false` | Server | During automatic operation, the driver takes over by moving the controller to a power notch |
| `chunkPreloadSeconds` | `20` | Server | Loads the chunks a train will reach within this many seconds in advance. 0 turns it off |
| `formationToolMaxCars` | `32` | Server | The most cars that can be placed at once, 1–128 |
| `enableCantCamera` | `true` | Player | The view tilts with the track |
| `allowPlacingVehiclesOnProtectedRail` | `true` | Server | Allows placing cars on locked track |

## Track and markers

| Setting | Default | Side | Description |
|---|---|---|---|
| `MarkerDisplayDistance` | `100` | Player | How far away the preview lines of markers are shown, in blocks |
| `disableAutoSplitByDefault` | `false` | Server | Long track isn't split into sections by default |
| `showRailLength` | `true` | Player | Shows the length of the track in the middle of the preview line |
| `markerDistancesMoreRealPosition` | `true` | Player | Draws the scale of a marker at more accurate positions |
| `mergeMarker` | `true` | Player | Shows only one kind of marker in the creative inventory |
| `connector search range` | `32` | Server | The longest distance for connecting wires |

## Sound

| Setting | Default | Side | Description |
|---|---|---|---|
| `sound train`, `sound gun` | `100` | Player | Volume of trains and of guns |
| `enableJointSound` | `true` | Player | The standard rail joint sound |
| `enableNotchSound` | `true` | Player | The standard sound of the controller changing notches |
| `runningSoundRange` | `16` | Player | How far away the running sound can be heard |
| `hornSoundRange` | `16` | Player | How far away a horn can be heard |
| `crossingSoundRange` | `64` | Player | How far away a level crossing alarm can be heard |
| `expandPlayableSoundCount` | `true` | Player | Raises the number of sounds that can play at the same time |

## Visual effects

Everything in this section is the player's own setting and takes effect at once.\
The options for snow on the track are under [Changed most often](#changed-most-often).

| Setting | Default | Description |
|---|---|---|
| `smoothVehicleAnimation` | `true` | Shows the animations of doors, pantographs and so on smoothly |
| `vehicleLightGradient` | `true` | The brightness of a car changes gradually from front to rear. Off gives the whole car the same brightness |
| `enableSmoothLight` | `true` | Goes with the option above and makes the change smoother |
| `do smoothing` | `true` | Smooth shading on built-in models |
| `distantHorizonsFarView` | `true` | Shows RTM content in the far view of Distant Horizons |

## Optimization

Everything in this section is the player's own setting and takes effect at once.

| Setting | Default | Description |
|---|---|---|
| `replayUnchangedModels` | `true` | Models that haven't changed reuse what was drawn last time instead of running their scripts every frame |
| `replayRegionMerge` | `true` | Merges the drawing of those models by 16×16 block areas. Helps most with shader packs |
| `bakeReplayedDraws` | `true` | Merges scattered small parts. Uses a little more video memory |
| `crossBlockEntityBatching` | `true` | Draws the models of neighboring blocks together |
| `instancedBatchFallback` | `true` | The replacement for the option above on systems such as macOS |
| `shaderPackViewCulling` | `true` | With a shader pack, models out of view aren't drawn. Their shadows are kept |
| `distantRailScriptThrottle` | `true` | Faraway turnouts no longer run their scripts every frame |
| `distantRailScriptNear` | `64` | From what distance something counts as far away (blocks) |
| `distantRailScriptBudgetMs` | `1.5` | Time per frame for updating faraway turnouts (ms) |
| `distantRailScriptMaxStaleMs` | `1000` | The longest a faraway turnout goes without an update (ms) |
| `railListPrewarm` | `true` | Prepares track you haven't seen yet in advance, so turning around doesn't stutter |
| `railListPrewarmBudgetMs` | `2.0` | Time per frame for that preparation (ms) |
| `mergeTransformedListDraws` | `false` | Also merges parts that have been moved. A few pixels at the edges may differ |
| `groupBlockEntityDrawsByState` | `false` | Groups drawing even further. Where two faces overlap, the other one may show |

`distantHorizonsFarTrainRange` (16384 blocks by default) is decided by the server. It's the farthest distance at which players are told where trains are. If you'd rather not reveal the positions of trains, lower it or set it to 0.

## Server

For the settings of server packs, see [Running a Server](server.md#sending-packs-to-players).

| Setting | Default | Description |
|---|---|---|
| `vehicleMovementBatching` | `true` | Combines the position packets of trains, so ping doesn't shoot up when there are many of them |
| `dataMapSkipUnchangedSync` | `true` | Doesn't send data again when a script writes the same value repeatedly |
| `fastChunkBookkeeping` | `true` | Lightens the load when a large number of chunks is kept loaded |
| `addAllowAllPermission` | `true` | Enables the `fixrtm.all_permit` permission |
| `addNegativePermission` | `true` | Enables the denying permissions that start with `negative.` |
| `enableBlockChangeLog` | `false` | Logs block changes |

## Compatibility and conversion

| Setting | Default | Description |
|---|---|---|
| `offThreadBlockEntityFix` | `true` | Prevents a freeze when used together with CB Multipart (Forge) |
| `projectRedWireFix` | `true` | Fixes ProjectRed wires and bundled cables that are powered again after their chunk was reloaded although the source is off (Forge) |
| `autoRestoreSameName` | `false` | Restores placeholders from old worlds directly when the names are the same |

## Other

| Setting | Default | Side | Description |
|---|---|---|---|
| `Gun Break Block` | `true` | Server | Bullets from guns and cannons can break blocks |
| `delete bat` | `false` | Server | Bats don't spawn |
| `version check` | `true` | Player | Checks for new versions of RTM and packs at startup |
| `maxDownloadKB`, `maxImageSize` | `4096` | Player | Size limits for images loaded from a URL (KB, pixels) |
| `actionPartsImprovements` | `true` | Player | Switches inside a car can't be clicked from too far away |
| `changeTestTrainTexture` | `true` | Player | Adds the word TEST to the icon of the test train |
| `useThreadLocalProperties` | `true` | Each | Fixes a problem with CustomNPCs. Needs a restart |
| `reduceConstructModelLog` | `true` | Each | Leaves the message about building each model out of the log |
| `addModelPackInformationInAllCrashReports` | `false` | Each | Adds the information of every pack to crash reports. Turns itself off again at every start |

## Tracking down display problems

If you're not sure which optimization is causing a problem, you can switch them on and off in the game with `/rtmrender`:

| Command | What it does |
|---|---|
| `/rtmrender` | Lists all the switches |
| `/rtmrender trainreplay off` | Turns one of them off. Join several names with `+` |
| `/rtmrender all off` | Turns everything off |
| `/rtmrender all on` | Goes back to what the config file says |
| `/rtmrender info` | Shows the switches, the shader pack and the graphics driver |

While something is off, a note is shown at the top left. These changes aren't saved, and everything is back to normal after a restart.\
You can also add something like `-Drtm.perf.trainreplay=false` to the launch arguments. It takes precedence over the config file.
