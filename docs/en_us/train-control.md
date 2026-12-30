# Automatic Train Control (TrainControl)

[Developing Add-on Mods](addon-dev.md) | [Home](../../README.en.md)

In the past, the only way for ATS, ATC or ATO to control a train was to move the driver's lever directly.\
As a result, the lever kept moving by itself, and when several systems were installed on one train, they fought over it.

So since RTMR 0.3.6, automatic systems can send commands of their own. The driver's lever stays where it is, and RTMR takes everything together and decides what the train should do.

Add-on mods use `tw.com.c_trec.rtmr.api.train.TrainControl`. Pack scripts call methods on the train entity; behind them is the same mechanism.

Trains that don't use this feature behave exactly as before, so there's nothing to worry about.

## Three terms to know first

- Lever: RTM's own notch, the value of `getNotch()`. Only the driver, NPCs, commands and `setNotch` change it. While ATO is running, the lever still stays where the driver put it.
- Request: a command an automatic system makes on a channel. You can send one yourself with `TrainControl.request` and give it a time limit, or register a `TrainControl.Channel` and let the server ask it every tick.
- Effective command: what the server gets every tick when it combines the lever with all the requests. The train speeds up and slows down by it, and the other cars of the formation follow the result of the control car.

## Channel kinds and how requests are combined

| Kind | For | What it can do |
|---|---|---|
| `PROTECTION` | ATS, ATC | Add braking, limit traction, apply the emergency brake |
| `AUTOMATIC` | ATO, TASC | Decide traction and braking in place of the driver while active |
| `ASSIST` | Other aids | Limit traction only |

The principle is quite simple, safety first:

1. If anyone asks for the emergency brake, the emergency brake is applied.
2. Without an emergency brake, the strongest brake wins. Strength is compared on the car's own brake table, and if the driver is braking harder, the driver's brake applies.
3. While there's any braking, there's no traction.
4. Traction is decided by the active `AUTOMATIC` channel. If there are several, the one activated last decides. If there are none, the driver's lever does. Finally, the traction limits of all channels are applied.

A few more things to keep in mind:

- Traction commands from `PROTECTION` and `ASSIST` are only used as limits.
- Brake commands from `ASSIST` are ignored.
- `AUTOMATIC` can't release a brake applied by a protection system.

### Can the driver take over?

While an `AUTOMATIC` channel is active, the driver's brake works as usual, but power has no effect.

If you want the driver to be able to take over with the lever, set `driverOverridesAuto` to `true` in the `Train` category of the config file. When the driver moves the lever to a power notch, that automatic system drops out.

After that, it has to be activated again before it takes effect. A request that was sent must first be released or expire, and a registered channel must return `null` from `poll` once.\
When a system drops out, the handlers registered with `TrainControl.onDriverOverride` and the channel's own `Channel.onDriverOverride` are notified.

## Steps for automatic systems

Every kind of train has a different number of notches, and making an automatic system fit each of them would be far too much trouble.\
So automatic systems have steps of their own, and RTMR converts them proportionally to the notches of each car.

The default is 35 power steps and 35 brake steps, from -35 to +35:

- `+1` to `+35`: traction. `+k` is k/35 of the car's highest power notch
- `0`: coasting
- `-1` to `-34`: service brake. `-k` is k/34 of the car's highest service brake
- `-35`: emergency brake

The JSON of a vehicle can change the number of steps, or switch to stepless control:

```json
"autoControlSteps": [5, 9],
"autoControlStepless": true
```

`autoControlSteps` is the number of power steps, followed by the number of brake steps including the emergency brake. There must be at least 1 power step and 2 brake steps, and at most 1000 of each.\
With `autoControlStepless` set to `true`, ratio commands are no longer rounded to steps. As long as the ratio isn't zero, at least one step is kept.

Between two notches, the acceleration is worked out proportionally. Both ends use the car's original calculation, including the speed limit of each notch and the acceleration script, so cars with their own acceleration scripts follow along smoothly too.

## Using it from an add-on mod

Methods that change the state only work on the server. Calling them on the client does nothing.\
Requests aren't saved either, so send them again after the server restarts.

### Sending a request yourself

```java
// ATC: brake at step -17, valid for 10 ticks
TrainControl.request(car, "mymod:atc", TrainControl.Kind.PROTECTION,
        TrainControl.Command.steps(-17), 10);

// no time limit, until it is released
TrainControl.request(car, "mymod:ato", TrainControl.Kind.AUTOMATIC,
        TrainControl.Command.power(0.6F), TrainControl.UNTIL_RELEASED);

TrainControl.release(car, "mymod:ato");
```

`car` can be any car of the formation.

Within one formation, a channel has only one request, and sending another replaces it. The time it was activated is kept, so this doesn't take control away from other `AUTOMATIC` channels.

The `Command`s you can use:

| Method | Meaning |
|---|---|
| `steps(int)` | Steps for automatic systems, see the previous section |
| `power(float)` | Traction ratio 0–1, where 1 is the car's highest power notch |
| `coast()` | Coasting, the same as `power(0)` |
| `brake(float)` | Service brake ratio 0–1. 1 is the highest service brake, not the emergency brake |
| `deceleration(float)` | Deceleration in km/h/s, converted with the car's deceleration table, up to the highest service brake |
| `carNotch(int)` | A notch of the car itself. The car's emergency notch means the emergency brake |
| `emergency()` | Emergency brake |
| `powerLimit(float)` | Traction limit as a ratio 0–1 |
| `powerLimitSteps(int)` | Traction limit in power steps for automatic systems |

### Registering a channel

If you need to calculate something from the state of the line every tick, it's easier to register a channel and let the server ask:

```java
TrainControl.registerChannel(new TrainControl.Channel() {
    public String id() { return "mymod:atc"; }
    public TrainControl.Kind kind() { return TrainControl.Kind.PROTECTION; }
    public TrainControl.Command poll(EntityTrainBase controlCar) {
        return overSpeed(controlCar) ? TrainControl.Command.steps(-20) : null;
    }
});
```

Returning `null` means there's no request for this tick.

`poll` is called every tick, once for the control car of every formation. With many trains that adds up, so please keep it as light as you can.\
If it throws an exception, that's logged once and the channel is skipped from then on. It won't crash the game.

### Reading the state

These methods work on both the server and the client:

| Method | Meaning |
|---|---|
| `effectiveNotch(car)` | The effective notch. Without an automatic system it equals the lever. Between two notches, it's the stronger one for braking and the weaker one for traction (at least P1) |
| `powerRatio(car)` | Effective traction ratio 0–1 |
| `brakeRatio(car)` | Effective service brake ratio 0–1; 1 during emergency braking |
| `isEmergencyBrake(car)` | Whether the emergency brake is applied |
| `activeChannel(car)` | The id of the channel that decides the effective command. An empty string means the driver's lever |
| `isControlled(car)` | Whether an automatic system is involved (the effective command may still be the same as the lever) |

To find out how many notches a car has, use `powerSteps`, `serviceBrakeSteps`, `emergencyNotch`, `maxServiceBrake`, `autoSteps` and `isStepless`.

## Using it from pack scripts

You don't have to write Java. Scripts on the server side can make requests for their own formation directly:

```javascript
// kind is "PROTECTION", "AUTOMATIC" or "ASSIST"; a ttl of 0 or less means until released
entity.requestControl("atc", "PROTECTION", -17, 10);        // steps for automatic systems
entity.requestControlRatio("ato", "AUTOMATIC", 0.6, 0, 10); // brake above 0 is a brake ratio, otherwise a traction ratio
entity.requestControlNotch("tasc", "AUTOMATIC", -3, 10);    // a notch of the car itself
entity.requestControlEmergency("ats", 0);                   // emergency brake
entity.releaseControl("ats");
```

The name of the pack is added to the channel id automatically, so it becomes `pack:<pack>/<channel>`. You don't have to worry about picking a name someone else already uses.\
If a call is wrong, or is made on the client, a warning is logged once and the request is ignored.

By the way, when you read a notch, watch which one you're getting:

- `su.getNotch()` in sound scripts is the effective notch, so you also hear acceleration and braking during automatic operation. If you need the position of the lever, use `su.getLeverNotch()`.
- `getNotch()` on the train entity is still the position of the lever. If a script calculates its own physics and should follow automatic systems, use `getEffectiveNotch()` instead.

## RTM's built-in ATS

RTM's built-in ATS uses this mechanism too, and no longer moves the lever straight to the emergency brake.

Once ATS trips, it applies the emergency brake on the `rtm:ats` channel until the train has stopped and the driver has moved the lever to the emergency notch. This state is saved with the car.

## What the screen shows

When an automatic system steps in and the effective command differs from the lever, the driving screen shows something like "P5 → B4 [ATC]": the lever, the effective command and the channel, in that order.\
That way the driver knows who is driving right now.

If you don't need it, turn off `showControlSource` in the `Train` category.

How a value between two notches is shown is decided by `controlSourceDetail`:

| Value | Shows | Example |
|---|---|---|
| `decimal` (default) | A decimal of the car's notch | P3.1 |
| `steps` | The whole notch plus the step of the automatic system; a percentage on stepless cars | P3 (22/35) |
| `percent` | The whole notch plus the percentage of full power or of the highest service brake | P3 63% |
| `none` | Only the whole notch | P3 |

This only affects the text on the screen. Sound scripts and gauges still read whole notches.

## Notch problems fixed along the way

While working on this, we also fixed a few old problems:

- Vehicles with fewer than 5 entries in `maxSpeed` use the default table instead (the same as KaizPatchX), so cars with a cab no longer fail because of it.
- The highest power notch is set by the shorter of `maxSpeed` and `accelerateions`, so the lever sound no longer keeps repeating at the top notch.
- The emergency brake key, and switching between forward and reverse, use the car's own emergency notch instead of a fixed -8.
- If `setVehicleState` sets a notch that's out of range, it stops at the car's limit and doesn't wrap around to the other end.
- The running sound decides whether the train is accelerating from the effective notch and the car's own speed table.
