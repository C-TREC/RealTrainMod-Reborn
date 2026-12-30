# Blockbench Models (.bbmodel)

[Making Add-on Packs](pack-making.md) | [Home](../../README.en.md)

## Overview

After making a model in Blockbench, you used to have to export it to OBJ or MQO before you could put it into RTM, and export it again after every change.

Now RTMR reads `.bbmodel` files directly. Just put the file into `modelFile` in the config. Everything else is written the same way as for an OBJ model, and the drawing optimizations apply as well.

In scripts, you can also turn parts around the pivot of their group, or play the animations you made in Blockbench.

## Writing the config

```json
{
  "name": "MyMachine",
  "model": {
    "modelFile": "mypack/my_model.bbmodel"
  },
  "machineType": "Light",
  "buttonTexture": "textures/mypack/button.png"
}
```

Put the `.bbmodel` under `assets/minecraft/models/`. The path is written the same way as for OBJ.\
Trains, bogies, signals, rails, machines: anything with `modelFile` in its config can use it.

## Groups are parts

The name of a group in Blockbench is the name of the part in RTM. `new Parts("door_L")` in a script refers to the group with that name.

When there are groups inside a group, a cube or mesh belongs to the innermost one. For example, a cube inside `body > door_L > handle` belongs to `handle`, not to `door_L`.

Other rules:

- A cube or mesh that isn't in any group becomes a part under its own name
- Groups with the same name are merged into one part, whatever level they're on
- Groups and elements with Export turned off aren't read
- Locators and Null Objects have no shape, so they're skipped too

Rotations set in Blockbench go straight into the shape. What you see there is what you get in the game.

## Supported elements

Cubes support per-face UV, Box UV (including mirroring), UV rotation, element rotation and Inflate. Faces with no texture assigned aren't drawn.

Meshes support triangles and quads. A quad is split into two triangles in Blockbench's vertex order. Faces with five or more vertices are skipped, so please cut them first.\
When a mesh is set to Smooth Shading, its group uses smooth normals.

## Orientation and scale

16 pixels in Blockbench are 1 block in RTM.

North in Blockbench (−Z) is the front of the model. When it's loaded, it's automatically turned to RTM's front (+Z), which is a 180-degree rotation around the Y axis.\
Models made in the Java Block/Item format are first moved horizontally so that they're centered on the origin.

If the direction isn't what you want, use `bbmodelRotation` to set the angles around the X, Y and Z axes. They're applied in the same order as the rotation of a Blockbench element:

```json
"model": {
  "modelFile": "mypack/my_model.bbmodel",
  "bbmodelRotation": [0, 90, 0]
}
```

Once this field is there, the automatic 180-degree turn no longer happens. For example, `[0, 0, 0]` keeps Blockbench's orientation.

## Textures

If the textures are embedded in the `.bbmodel` (which is Blockbench's default), you don't have to set anything. An image used by several models is loaded only once.

To use textures from a resource pack instead, put the texture's name in Blockbench and the path into `textures`:

```json
"textures": [
  ["body.png", "textures/mypack/body_red.png"],
  ["glass", "", "AlphaBlend"]
]
```

- The name works with or without `.png`
- The name `default` applies to every texture that isn't listed separately
- The options from the third field on (`Light`, `AlphaBlend`, light textures and so on) are the same as for OBJ models
- An empty path keeps the embedded image and only applies the options

In formats that can only use one texture, such as Modded Entity and Bedrock, every face uses the default texture. Other textures in the file aren't used.

If you see a black and magenta checkerboard, that texture is neither embedded nor listed in `textures`. The log will have a `[bbmodel]` warning about it.

## Turning parts in scripts

To turn a part such as a door, you used to have to measure the coordinates of the pivot yourself.\
Now you just write the name of the group. There's nothing extra to declare or import:

```js
function init(par1, par2) {
    door = renderer.registerParts(new Parts("door_L"));
}

function render(entity, pass, par3) {
    GL11.glPushMatrix();
    renderer.rotate(angle, 'Y', "door_L"); // rotate around the pivot of the door_L group
    door.render(renderer);
    GL11.glPopMatrix();
}
```

`renderer.rotate(angle, axis, group)` does the same as the original `renderer.rotate(angle, axis, x, y, z)`, except that the pivot comes from Blockbench. The original form still works.

If you need the coordinates themselves, `renderer.getPivot(group)` returns `[x, y, z]` in blocks.

The coordinates are already converted to the position in the game, including the orientation change described above and `bbmodelRotation`. So if you move the pivot in Blockbench later, the script doesn't have to change.

A few small things to watch for:

- If several groups have the same name, the pivot of the first one is used
- If the model isn't a `.bbmodel` or the group can't be found, `getPivot` returns `null` and `rotate` doesn't rotate. The log gets a warning, and the game carries on as usual

### If you want to write the coordinates yourself

You can also give the coordinates yourself, as with an OBJ model, but the numbers from Blockbench have to be converted first:

- Default orientation: put a minus sign on x and z, then divide everything by 16. For example, (12, 0, 33.6) becomes (-0.75, 0, -2.1)
- With `bbmodelRotation: [0, 0, 0]`: just divide by 16
- Java Block/Item format: subtract 8 from x and from z first

## Playing Blockbench animations

Animations made in Blockbench can be played from the render script.

Animations inside the `.bbmodel` are read automatically. Animation files in the Bedrock format (`.animation.json`) go into `bbAnimations`, with paths written the same way as for `modelFile`:

```json
"model": {
  "modelFile": "mypack/my_model.bbmodel",
  "bbAnimations": ["mypack/my_model.animation.json"],
  "rendererPath": "scripts/mypack/RenderMyModel.js"
}
```

Animations need a format with bones, such as Generic Model, Modded Entity or Bedrock Entity. The Java Block/Item format has no bones that can move, so it can't be used.

Then, before drawing each part, call `renderer.pose(entity, group, animation, time)`:

```js
function render(entity, pass, par3) {
    var t = (renderer.getSystemTimeMillis() % 100000) / 1000.0; // for example: seconds taken from the clock
    GL11.glPushMatrix();
    renderer.pose(entity, "door_L", "animation.door.open", t);
    door.render(renderer);
    GL11.glPopMatrix();
}
```

The time is in seconds, the same as on the Blockbench timeline. How far to play is up to the script.\
The movement of a parent group carries its child groups along. If `door_L` is inside `body`, for example, it moves whenever `body` moves.

### Playing several animations at once

Write the animations and their times as arrays, for example `renderer.pose(entity, "arm", ["walk", "wave"], [t1, t2])`.

The animations are added on top of each other in order. An animation set to Override first returns the part to its original pose and is then applied. Blend Weight works too.

### Loop modes

The same as in Blockbench:

- Loop: starts over from the beginning after the end
- Hold: stays in the last pose
- Once: no longer applied after the end, and the part returns to its original pose

`renderer.getAnimationLength(animation)` gives the length of an animation in seconds, and `renderer.hasAnimation(animation)` tells you whether an animation exists.

### Molang

Keyframes can use Molang expressions. They're calculated the same way as in Blockbench's preview, including the `math.` functions (trigonometry uses degrees), conditions, `loop` and variables.

The `query.` values you can use:

- `query.anim_time`: the time of the animation
- `query.life_time`: the time given by the script
- `query.delta_time`, `query.time_of_day`, `query.moon_phase`, `query.ground_speed`, `query.distance_from_camera`, `query.get_default_bone_pivot` and so on

Any other `query.` without a value counts as 0 and leaves a warning in the log.

To pass a value from the script to an animation, use `renderer.setMolang(entity, "v.speed", value)`. To read one, use `renderer.getMolang(entity, "v.speed")`. Variables belong to each entity and are kept when you change animations.

Values written like `v.speed = 2` in Blockbench's Variable Placeholders are used as defaults when the script hasn't set them. Controls for the preview, such as sliders, count as 0.

## Sounds, particles and the timeline

The sounds, particles and timeline of an animation are triggered when the script calls `renderer.playAnimationEffects(entity, animation, time)`.

Usually it's enough to call it in `render` on every draw. It runs the keyframes that have passed since the last call, and calling it several times with the same time doesn't trigger them twice.\
The first call only runs keyframes at exactly that time. When a looping animation starts over, they're triggered again.

What goes into the Effect field is a Minecraft ID:

- Sounds: for example `minecraft:block.note_block.bell`, or a sound from a resource pack
- Particles: for example `minecraft:flame`

With a Locator set, the effect appears where the locator is at that moment. Without one, it appears at the origin of the model.\
The Pre-Effect Script of a particle and the scripts on the timeline run as Molang, so you can use them to set variables.\
A sound or particle that can't be found is skipped, with a warning in the log.

## Not supported yet

- Animation Controllers
- IK of Null Objects, and the bones of an Armature
- Settings to do with time, such as `anim_time_update`, `start_delay` and `loop_delay`. The time is always decided by the script
- Bedrock particle effect files (Snowstorm)
