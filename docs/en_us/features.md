# Features

Previous: [Add-on Packs](packs.md) | [Home](../../README.en.md) | Next: [About Optimization](performance.md)

This page is about what RTMR adds or changes.\
The way RTM itself is played hasn't changed, so we won't repeat that here. If you've never played RTM, install Patchouli and have a look at the in-game RTM Guide.

## Formation Tool

Placing a train used to mean putting the cars on the track one by one, then coupling them one by one with a crowbar. By the end of a sixteen-car train, your hand was sore.

With the Formation Tool, you can now do it all on one screen:

- Pick cars from a list and change their order and direction
- Set the lights, pantographs, destination signs and so on, for a single car or for all of them
- Save it as a template and use it again next time

When you're done, press ESC to close the screen, then right-click a rail. The whole train appears on the track, already coupled.

Middle-click an existing train with the tool in hand, and its formation is read into the tool.\
If you copy a coupled train directly with a middle click, it's also lined up along the track and coupled when you place it.

Placing a formation needs creative mode or OP permission. You can place up to 32 cars at a time, and the server can change that limit.

The idea and the artwork of this feature come from the Nextrain (新時速) mod by Dovecot Studio (鴿舍). Our thanks to them.\
Dovecot: [bilibili](https://space.bilibili.com/1022685275), [website](https://dovecot.dev/nextrain/)

## Train selection screen

RTM's original selection screen feels rather scattered. The menu is on the left but the slider is on the right, and nothing tells you what the text box at the top right is for.

So we made a new one. Models are grouped by pack, the search finds what you mean even if you don't type it exactly, and the model in the middle can be turned and zoomed. Name, color, parameters and other settings are tucked away in the foldable page on the right. Double-click a model to pick it and close the screen right away.

The new screen is the default. If it isn't for you, turn off `newModelScreen` in the settings to get the original back. It's the very first row of the config screen.

## Pack manager

You can add and remove packs without restarting the game. See [Add-on Packs](packs.md) for details.

## Signal flags

There's a red one and a green one. You can hold them in either hand, and the cloth sways gently when a flag is unfurled.

Hold the middle mouse button with a flag in hand to open a wheel. From there you can furl or unfurl the flags, or give one of three signals: Coupling notice, Inch forward and Stop.\
The signals are animations made in Blockbench, and other players can see what you're signaling. It's great for two people shunting trains together.

To add signals of your own, see [Making Add-on Packs](pack-making.md).

## Snow on the track

Snow all over the ground, but perfectly clean track: that always looked a bit odd.

Now, when there's snow around it, track in the open gets a thin layer too. Where snow meets bare track, such as at a tunnel entrance or under the edge of a roof, it gradually thins out.\
In a thunderstorm with snow it piles up deeper and deeper until even the rails are buried, and they only show again after a train has run through. Trains running over snow also throw up snow spray, and the faster they go, the more you'll see.

This only changes what you see. No blocks are actually placed. If you don't like it, turn off `snowOnRoadbed` in the settings.

## No more rain or snow inside cars

When it rained, the rain used to fall straight through the roof into the car. Even sitting on the train felt like getting rained on.\
Now rain and snow stop at the roof. There's nothing to set; you have it as soon as you update.

## Walking around on trains

You can leave your seat and walk around the car while the train is moving. The floor and your view tilt with slopes and cant. If you can't get used to that, turn off `enableCantCamera`.

When you get off, you stay where you were sitting instead of being thrown out of the car.

## Driver's seat height

The driver's seat is 0.15 blocks lower in 1.7.10 than in 1.12.2. It's not much, but anyone who's used to one of them is sure to notice.\
Choose the one you like with `/rtm driverheight` or with `driverHeight` in the settings. It only affects you.

## Automatic control

Systems such as ATS, ATC and ATO now control the train with their own commands and no longer move the driver's controller. The emergency brake always comes first.\
When a system steps in, the driving screen shows something like "P5 → B4 [ATC]", so you can see at a glance who is in control.

## Far view

With Distant Horizons installed, track and moving trains beyond your render distance show up in the far view.\
Standing somewhere high and watching a train slowly head off into the distance is one of our own favorites.

## Optimization

To bring RTM to a new version without breaking compatibility, this is where most of our time actually went.

It's a fairly long story, so it has a page of its own: [About Optimization](performance.md).

## MCTE

MCTerrainEditor has been ported along with it. You don't need to install it separately.

## Add-on mods

If you'd like more complete signaling or automatic operation, there are some mods that go with RTMR. See [Add-on Mods](addons.md).
