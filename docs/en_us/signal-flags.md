# Hand Signals for the Signal Flags

[Making Add-on Packs](pack-making.md) | [Home](../../README.en.md)

## Overview

Hold the pick block key (the middle mouse button by default) with a signal flag in hand, and the flag wheel appears.

RTMR comes with three signals: "Coupling notice", "Inch forward" and "Stop". But every railroad signals a little differently, and we could never make them all.\
So packs and resource packs can add signals of their own, with movements made in Blockbench. You need RTMR 0.3.7-beta or later.

A signal is made of two files:

- An action file: the name on the wheel, which flags are needed, whether they're unfurled or furled, and which animation to play
- An animation file: a Bedrock animation exported from Blockbench (`.animation.json`). One file can hold many animations

The built-in signals use the same format. If you'd like an example, see [signal_flag_actions](../../common/src/main/resources/assets/rtm/signal_flag_actions) and [signal_flags.animation.json](../../common/src/main/resources/assets/rtm/animations/signal_flags.animation.json).

## Where the files go

Here's an example: a pack with the namespace `abc_rail` that adds a "Depart" signal, raising the green flag:

```
assets/abc_rail/
├─ signal_flag_actions/depart.json
├─ animations/flags.animation.json
└─ lang/
   ├─ en_us.json
   └─ zh_tw.json
```

Action files must be in `assets/<namespace>/signal_flag_actions/`. Animation files can be anywhere under `assets/`.\
Use lowercase letters, digits and underscores for folder and file names.

The ID of a signal comes from where its action file is. In this example it's `abc_rail:depart`.\
Please use your own namespace so that it doesn't clash with someone else's pack.

Also, if a resource pack has a file in the same place, it replaces the original signal. So you can use this to replace the built-in ones too.

## The action file

`signal_flag_actions/depart.json`:

```json
{
  "name": "abc_rail.signal_flag.depart",
  "order": 100,
  "needs": ["green"],
  "red": "furled",
  "green": "unfurled",
  "animation": {
    "file": "abc_rail:animations/flags.animation.json",
    "name": "animation.abc_rail.depart"
  }
}
```

| Field | Description |
|---|---|
| `name` | The name shown on the wheel. It can be a translation key from a language file, or just plain text. |
| `order` | The order on the wheel, smaller numbers first. The built-in signals are 10, 20 and 30; we suggest starting from 100 for packs. 1000 if left out. |
| `needs` | The flags that must be in hand: `"red"`, `"green"`, or both. If they aren't, the wheel doesn't show this signal. |
| `red`, `green` | What happens to the flag of that color when the signal is chosen: `"unfurled"`, `"furled"` or `"keep"` (stays as it is). `"keep"` if left out. |
| `animation` | `file` is where the animation file is, written as `namespace:path`. `name` is the name of the animation in that file. |
| `icon` | Optional. A small icon below the name. It can be an image (`namespace:textures/….png`, scaled to 16×16) or an item ID (such as `minecraft:bell`). If left out, the flags used by the signal are shown. |

If you use a translation key for the name, add a file for each language to `lang/`, for example `lang/en_us.json`:

```json
{
  "abc_rail.signal_flag.depart": "Depart"
}
```

## Making the animation

We've prepared a template, [signal_flag_poses.geo.json](../templates/signal_flag_poses.geo.json). It's a player holding both flags.

Open it in Blockbench, make your animation in the Animate tab, and export it as a Bedrock animation file. That's it. There are four bones you can move:

| Bone | What it is |
|---|---|
| `rightArm` | The arm holding the red flag |
| `leftArm` | The arm holding the green flag |
| `rightItem` | The red flag in the hand |
| `leftItem` | The green flag in the hand |

While you're making it, keep in mind:

- Always work with the red flag in the right hand and the green flag in the left. If a player holds them the other way around, the game mirrors the movement automatically.
- Don't move the pivots of `rightItem` and `leftItem`, and don't rename the bones.
- Only rotation is read. Position and scale have no effect.
- Keyframes support linear and smooth (catmullrom). Values must be numbers; Molang expressions count as 0.
- Bones you don't use keep their usual pose. You don't need to do anything about them.

The animation file for "Depart", `animations/flags.animation.json`:

```json
{
  "format_version": "1.8.0",
  "animations": {
    "animation.abc_rail.depart": {
      "loop": "hold_on_last_frame",
      "animation_length": 0.5,
      "bones": {
        "leftArm": {
          "rotation": {
            "0.0": [-20, 0, 0],
            "0.5": [-170, 0, 0]
          }
        },
        "leftItem": {
          "rotation": [90, 0, 0]
        }
      }
    }
  }
}
```

## How a signal ends

This depends on the loop mode of the Blockbench animation:

| Loop mode | `loop` in the file | What happens |
|---|---|---|
| Loop | `true` | Repeats until another signal is chosen. |
| Hold | `"hold_on_last_frame"` | Plays once and stays in the last pose until another signal is chosen. |
| Once | `false` or left out | Plays once and then goes back to standby. |

## Checking it in the game

If you've made a resource pack, press F3+T after a change to load it again. If it's in an RTM add-on pack, reload it in the pack manager.

If it doesn't show up on the wheel or the movement is wrong, look in `logs/latest.log` for messages starting with `[RTM] signal flag`.

The animation is played by each player's own game, so the server doesn't need to install anything.\
Other players do need the same pack or resource pack to see the new movement, though. Those without it see the usual pose, but whether the flags are unfurled or furled is still shown correctly.

We're looking forward to seeing the signals of your own local railroad!
