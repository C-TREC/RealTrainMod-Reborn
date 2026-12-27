# Developing Add-on Mods

Previous: [Making Add-on Packs](pack-making.md) | [Home](../../README.en.md) | Next: [Compatibility and Known Issues](compatibility.md)

This is for people who want to make an add-on mod in Java or Kotlin.\
All the classes meant for use from outside are in `tw.com.c_trec.rtmr.api`. This is still a beta, so they may change later. Please be prepared for that.

## Automatic train control

`tw.com.c_trec.rtmr.api.train.TrainControl`

Systems such as ATS, ATC and ATO can send their own commands without moving the driver's controller. The effective command is worked out from the controller and the requests of all the systems, and the emergency brake comes first.\
Pack scripts can use it too.

For the full documentation, see [TrainControl](../TrainControl.md#english).

## Other hooks

| Class | What it's for |
|---|---|
| `api.train.TrainSpawner` | Getting the list of trains and placing trains from code |
| `api.train.TrainEvents` | Events for trains being placed, broken, clicked, spawned and so on |
| `api.train.TrainPowerHooks` | Control power, and factors for traction and braking |
| `api.train.BogieMaintenance` | Detaching and reattaching bogies, and jacking up cars |
| `api.rail.RailLayer` | Laying straight track from code |
| `api.rail.LoadedRailBlocks` | Getting the track in loaded chunks |
| `api.RtmSteelmaking` | Disabling RTM's steelmaking |
| `api.model.BBModels`, `BBAnimator` | Using Blockbench models and animations |

For how to use `TrainSpawner`, `TrainEvents`, `TrainPowerHooks`, `BogieMaintenance`, `RailLayer` and `RtmSteelmaking`, see [Add-on Hooks](../AddonHooks_TM.md#english). For Blockbench, see [Blockbench Models](../BBModel.md#english).

## Compiling

RTMR isn't on Maven yet. Please download the jar for your loader and use it as a dependency.\
The classes in `rtmr-universal` are in jars inside the jar, so you can't compile against it. Use `rtmr-fabric` or `rtmr-forge` instead.

## License

RTMR is released under the LGPL 3.0. The license of your add-on mod is up to you, but if you copy or modify RTMR's code, please follow the [license page](license.md).
