# Add-on Hooks

[Developing Add-on Mods](addon-dev.md) | [Home](../../README.en.md)

This document is for people who want to make an add-on mod in Java or Kotlin.

Some things are hard to do from another mod alone, such as taking a bogie off a car, jacking up a car body, or placing a car from code.\
So RTMR provides these hooks, and add-on mods don't have to change RTM's code themselves.

Accelerating and braking a train is a separate system; see [TrainControl](train-control.md).

| Class | What it can do |
|---|---|
| [`TrainSpawner`](#trainspawner-placing-trains) | Get the list of trains, place trains |
| [`BogieMaintenance`](#bogiemaintenance-removing-and-refitting-bogies) | Detach, move and reattach bogies, jack up the car body |
| [`TrainPowerHooks`](#trainpowerhooks-power-and-force) | Control the power, adjust the force of traction and braking |
| [`TrainEvents`](#trainevents-train-events) | Events for trains being placed, broken, clicked and so on |
| [`RtmSteelmaking`](#rtmsteelmaking-disabling-steelmaking) | Disable RTM's steelmaking |
| [`RailLayer`](#raillayer-laying-track) | Lay and remove straight track |

The first four are in `tw.com.c_trec.rtmr.api.train`, `RtmSteelmaking` is in `tw.com.c_trec.rtmr.api`, and `RailLayer` is in `tw.com.c_trec.rtmr.api.rail`.

## Before you use them

- When no add-on mod uses these hooks, RTM behaves exactly as before, and nothing extra goes into the save.
- Methods that change the state only work on the server. Called on the client, they return `false` or `null`, or do nothing.
- The state is synced to clients automatically and saved with the vehicle.
- If a handler you registered throws an exception, it's logged once and the handler is skipped from then on. It won't crash the game.
- To store your own data on a car, use `tw.com.c_trec.rtmr.entity.train.ext.TrainAddonData`, with your mod id as the namespace.

---

## TrainSpawner: placing trains

### Getting the list of trains

```java
List<TrainSpawner.TrainModelInfo> listModels(String subType)   // "EC" / "DC" / "CC" / "TC" / "Test", null = all
TrainSpawner.TrainModelInfo getModel(String name)
```

The list is sorted by name and works on both the server and the client. In multiplayer, the client sees the models of the server.\
It only reads the configs and doesn't build any models to make the list, so you can call it without worry.

What's in `TrainModelInfo`:

| Field | Contents |
|---|---|
| `name` | The model name, which is the name used by the vehicle's ResourceState |
| `subType` | `EC`, `DC`, `CC`, `TC`, `Test` (trainType in the config) |
| `carLength` | The length of the car between the coupler faces at both ends, equal to `2 × trainDistance` (blocks) |
| `trainDistance` | The distance from the center of the car to the coupler face (the value from the config) |
| `bogiePos` | The positions of the two bogies relative to the center of the car, `{x, y, z}` (a copy). z runs along the car body; slot 0 is the front, where z is positive |
| `bogieModelFile` | The model files of the bogies in slots 0 and 1 (modelFile of bogieModel3, may be null) |

### Placing a car

```java
EntityTrainBase spawnCar(Level level, String modelName, double x, double y, double z, float yaw,
                         Consumer<EntityTrainBase> beforeSpawn)
```

This does the same as a player placing a car with a train item. It looks for track below (x, y, z), puts the car at the nearest position on it, and the car becomes a formation of its own.

- `yaw` is the direction the front of the car faces. The closer of the two directions along the track is used. To match the direction of a car placed by a player, pass `-player.getYRot()`.
- `beforeSpawn` is called before the car is added to the world. Write your `TrainAddonData` here and it's included in the very first sync. Pass null if you don't need it.
- The kind of vehicle (electric car, diesel car and so on) is decided by the model.
- It doesn't check for obstacles and doesn't use up an item. Please check those yourself first.

If the model doesn't exist or there's no track there, it returns `null`.

---

## BogieMaintenance: removing and refitting bogies

Every car always has two bogies, in slot 0 and slot 1. Their positions come from the config.\
Detaching and reattaching both work by slot.

### Detaching

```java
boolean detach(EntityTrainBase car, int slot)
```

The train must have stopped first (its speed must not be above `STOPPED_SPEED`).

Once detached, the bogie stays where it is. It no longer moves with the car, and no longer couples or collides with other bogies.\
Players can walk up to it and slowly push it along the track, at most 0.04 blocks per tick.

If the bogie was already detached, this also returns `true`. If the train is still moving or the chunk the bogie is in isn't loaded, it returns `false`.

### Moving a detached bogie

```java
boolean moveAlongRail(EntityBogie bogie, double distance)   // moves along the track under it; positive = the direction of the track itself, continuing onto the next track
boolean moveDetachedBogie(EntityBogie bogie, double x, double y, double z, float yaw)   // puts it anywhere, no track needed
```

These only work on detached bogies. If there's no track under the bogie or at the destination, `moveAlongRail` returns `false` and the bogie doesn't move.

### Reattaching

```java
boolean attach(EntityTrainBase car, int slot, EntityBogie bogie)
```

The slot must be empty, and the bogie you're fitting must be detached. Once fitted, it's lined up automatically.

The bogie can come from another car. In that case the two bogies swap owners: the one that belonged to this slot now belongs to the other car, and stays where it is, still detached. The bogie data goes along with each bogie.

Please note that RTMR doesn't check whether the bogie suits the car, or whether it's lined up.\
Whether it can be fitted is for your mod to decide. If you want to check the distance, use `getSlotPosition` below.

### Looking things up

```java
Vec3 getSlotPosition(EntityTrainBase car, int slot)   // where the bogie of this slot belongs (at track height, without the lift)
boolean isDetached(EntityTrainBase car, int slot)
boolean isDetached(EntityBogie bogie)
EntityTrainBase getCar(EntityBogie bogie)
int getSlot(EntityBogie bogie)
EntityBogie getBogie(EntityTrainBase car, int slot)
```

### Bogie data

```java
CompoundTag getBogieData(EntityTrainBase car, int slot, String namespace)
void setBogieData(EntityTrainBase car, int slot, String namespace, CompoundTag tag)
```

This is used just like `TrainAddonData`, except that the data goes with the bogie. It's a good place to record things like wheel wear.\
Passing `null` or an empty tag deletes the data of that namespace.

### Jacking up the car body

```java
float getLift(EntityTrainBase car)
void setLift(EntityTrainBase car, float lift)   // server side; limited to [0, EntityTrainBase.MAX_LIFT = 8]
```

The car body rises by `lift` blocks. What you see, the collision, the seats, players standing on the car and the pantographs all go up with it.\
Bogies that are still attached stay on the track, so you can jack up the car first and then push the bogies out.

If you want it to rise slowly, just set a new height every tick. The client fills in the motion in between.

### Trains under maintenance

```java
boolean isImmobilized(EntityTrainBase car)
boolean isImmobilized(Formation formation)
boolean isMountBlocked(EntityTrainBase car)   // works on both sides
```

As soon as a bogie is detached or a car body is jacked up:

- The whole formation can't move, and doesn't coast either
- Nobody can get on that car, and players who click it see a message

People who are already sitting in the car aren't made to get off. If you need that, please handle it yourself.

When a detached bogie is clicked, RTM does nothing. Use [`TrainEvents.onInteract`](#trainevents-train-events) to decide what should happen.

### Saving and limits

- Whether a bogie is detached, its position, the lift height and the bogie data are all saved with the vehicle. After loading, everything is back where it was.
- If a player breaks a detached bogie, the whole car is removed, the same as with a normal bogie. If you don't want that, block it with `TrainEvents.onBreak`.
- A car body doesn't fall when nothing is holding it up. It stays at the height you set.

---

## TrainPowerHooks: power and force

### Control power

```java
boolean hasControlPower(EntityTrainBase car)                    // true by default; works on both sides
void setControlPower(EntityTrainBase car, boolean powered)      // server side; the whole formation
void setCarControlPower(EntityTrainBase car, boolean powered)   // server side; only this car
```

After control power is turned off:

- The train's lights and interior lights go out, and the control panel shows them as off too. The original switch positions are kept, so they come back on when power returns.
- The doors can't be opened or closed and stay as they are.
- RTM's built-in ATS doesn't work.

RTMR doesn't merge this state automatically after trains are coupled or separated. Please set it again from your mod.\
Keep values such as the battery charge in `TrainAddonData` yourself.

### Force of traction and braking

```java
interface ForceFactor { float traction(EntityTrainBase controlCar); float brake(EntityTrainBase controlCar); }   // 1 by default
void registerForceFactor(ForceFactor f) / unregisterForceFactor(ForceFactor f)
float tractionFactor(EntityTrainBase controlCar)   // all factors multiplied together, limited to [0, MAX_TRACTION_FACTOR = 2.0]
float brakeFactor(EntityTrainBase controlCar)      // all factors multiplied together, limited to [0, MAX_BRAKE_FACTOR = 2.0]
```

After RTM has worked out the acceleration, it's multiplied by the factor given here. For example, if worn wheels leave only 80% of the braking force, have `brake` return 0.8.

- If several mods register at the same time, all their factors are multiplied together, and the result is limited to between 0 and 2.0.
- Coasting resistance, gradients, the braking of the built-in ATS and the speed limit of each notch aren't affected.
- Both methods are called every tick for every control car. Please work out the values beforehand and only read them here.

---

## TrainEvents: train events

```java
void onPlace(PlaceHandler h)        // InteractionResult onPlace(Player, ItemStack, Level, BlockPos)
void onBreak(BreakHandler h)        // boolean onBreak(Player, EntityTrainBase)
void onInteract(InteractHandler h)  // InteractionResult onInteract(Player, InteractionHand, EntityTrainBase car, EntityBogie bogie)
void onSpawned(Consumer<EntityTrainBase> c)
void onRemoved(Consumer<EntityTrainBase> c)
void unregister(Object handler)
```

| Event | When | Return value |
|---|---|---|
| `onPlace` | Server side, when a player clicks a block with a train item, before RTM looks for track | `PASS` places the car as usual. Any other value doesn't place it and ends with that result |
| `onBreak` | Server side, when a player breaks a car and has already been confirmed to have permission to edit vehicles | `true` keeps the car |
| `onInteract` | Both sides, when a player right-clicks a car body or a bogie, before RTM handles it | `PASS` carries on as usual. Any other value ends with that result. Please return the same kind of result on both sides |
| `onSpawned` | Server side, after a car is placed with a train item or `TrainSpawner` | None |
| `onRemoved` | Server side, when a car is broken. Unloading a chunk doesn't count | None |

In `onInteract`, `bogie` is the bogie that was clicked, or `null` if it was the car body. If the client doesn't know yet which car it is, `car` is `null` too, so please check first.

By the way, while a player holds the use key, vanilla sends another interaction every 4 ticks. You can use that to make something that reacts to a long press.

---

## RtmSteelmaking: disabling steelmaking

```java
void disable(String modId)   // call once when your mod initializes (on both sides); modId is shown in messages and the log
void enable(String modId)    // undoes disable() for this add-on mod
boolean isEnabled()          // true by default
String disabledBy()          // the add-on mods that disabled it, separated by commas
```

This is for mods that want to design their own steelmaking process. RTM's steelmaking is written in code and can't be turned off with a data pack, which is why this method exists.

While it's disabled:

- Stirring hot pig iron doesn't turn it into steel. The temperature still rises
- New converters can't be built, and existing ones don't make any more steel
- Steel that's already made can still be poured out, and breaking a converter still gives the steel ingots back

Pig iron, coke and other machines aren't affected. The recipes for fire bricks, bellows and so on are in the data pack, so disable them with your own data pack.

---

## RailLayer: laying track

```java
RailLayer.LaidRail layStraight(Level level, BlockPos start, BlockPos end, RailLayer.Options options)
boolean remove(Level level, RailLayer.LaidRail rail)
boolean isPresent(Level level, RailLayer.LaidRail rail)
```

### Laying

This is the same as putting a marker at each end and building with a rail item. For now, it can only lay straight track.

- `start` and `end` are both part of the track. They must be at the same height and have the same X or Z, with a length of at least 2 blocks.
- Every block the track passes through must be air or a marker. If even one is blocked, nothing is placed and `null` is returned. Track has a width: the default `1067mm_Wood` is 3 blocks wide.
- No items are used up, and no chat messages are sent.

`Options(model, ballast, ballastHeight, autoSplit)`:

| Field | Contents |
|---|---|
| `model` | The name of the rail model. `null` is RTM's default (`1067mm_Wood`) |
| `ballast` | The block for the roadbed. `null` is the default (gravel), and `Blocks.AIR` means no roadbed |
| `ballastHeight` | The height of the roadbed. 0 or less is the default, 0.0625 |
| `autoSplit` | Whether to split the track into sections across chunks, the same as the rail item's option |

If you'd rather not fill them in one by one, `Options.defaults()` is the default track, and `Options.noBallast()` is the default track without a roadbed.

### Removing

After laying track you get a `LaidRail(start, end, cores, blocks)`. You need it to remove the track later, so save it in your own data with `save()` and `LaidRail.load(tag)`.

`remove` takes out the whole piece of track and drops no items.\
If different track is there by now, it does nothing, so you don't have to worry about removing the wrong one. Track that players connected to it isn't affected either.
