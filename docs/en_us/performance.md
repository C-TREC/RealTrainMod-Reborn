# About Optimization

Previous: [Features](features.md) | [Home](../../README.en.md) | Next: [Controls and Keys](controls.md)

There's nothing on this page you have to know. You can skip it and play just fine.\
But optimization is probably what we spent the most time on, so we wanted a place to tell the story properly, once.

## Performance in the early days of the port

RTM is a mod from long ago, and it draws things the way it was done back then. How a model moves and when a light comes on are all left to the scripts in the packs, which have to run again every frame.\
That's also part of RTM's charm: authors can do anything they like.

But on newer versions, the way Minecraft draws is completely different.\
When we first got RTM running, a depot with 24 turnouts gave us just 28 frames per second. The same place gives about 200 in 1.12.2.

The easiest way would have been to throw out all the old parts and rewrite them the way the new version does things. But then every pack people have made over the past ten years would have stopped working.

We didn't want that.\
So from that point on, one thing was settled: pack scripts must run as they always have, and the picture must stay the same as before. We could only optimize where nobody would see it.

## Fewer repeated drawing steps

The problem back then wasn't actually complicated. For every little part it drew, the game set up the drawing state all over again and sent every parameter to the graphics card once more, whether or not it had changed.

With those repeated steps gone, the same depot went from 28 back up to about 140 frames per second.\
Later we also stopped turnouts from working out their curved shape again every frame, and had all the parts of one block sent in one go. Bit by bit, we got close to the level of 1.12.2.

Faraway turnouts no longer run their scripts every frame either. At that distance, you really can't tell that a switch blade has moved a few centimeters.\
Looking across another depot from far away, this alone took us from 97 to 137 frames per second.

## Reusing what hasn't changed

Still, the scripts kept running.

The timetable in a station, the poles beside the track, the trains parked in a depot: none of them move at all, and yet their scripts ran every frame, only to draw exactly what they had drawn the frame before.

So we tried another idea: have RTMR remember what was drawn last time, and simply use it again if nothing has changed.\
The script only runs again when a light comes on, a door opens or a neighboring block changes. Even when nothing happens, it checks again every few seconds.

What it remembers can also be put together. A hundred insulators used to take a hundred draws; now the ones close to each other are merged into one.\
With a shader pack, every extra draw is expensive, so that's where you notice it most.

In a test scene packed with objects, the time spent drawing RTM blocks went from about 60 ms per frame down to 15 ms, and with shaders on, from about 80 ms down to 17 ms.

Working out whether something has really changed turned out to be much harder than we imagined. Scripts can do anything, and if you miss one thing, the picture stays stuck the way it was. We went back and fixed this part quite a few times.

## Memory and loading time

Once the picture ran smoothly, memory was the next problem.

We normally play with 158 packs. Just getting into the game took more than 5 GB of memory, which is a real struggle for a weaker computer.

When we looked into it, we found that what took up the most memory wasn't the models but the scripts. Every script carried its own complete environment to run in, and most of those models are never seen by the player at all.

So we did a few things:

- Scripts share the same environment
- Models are built in the background when something nearby first uses them, nearest first
- Shape data that isn't needed for now is moved to the disk and read back when it is
- Models that haven't been used for 10 minutes are dropped from memory

With the same 158 packs, loading went from about 60 seconds to 22, and the memory shown on the F3 screen after entering a world went from about 5.7 GB to 1.5 GB.

The price is that a model appears a little late the first time, and when you've just entered a world you'll see trains pop up one after another. We think it's worth it, but you can of course [turn it off](packs.md#models-appear-a-little-late).

And to be honest about it: the more places you visit, the more the memory use still slowly grows.

## Servers and the network

For a while, the server wasn't lagging at all, and yet everyone's ping kept shooting up.

The cause was having too many trains. Every tick, the body and the bogies of every car told all the players where they were, even the ones standing still in a depot.\
Forty parked cars sent 1,260 packets per second to each player.

Now, cars that aren't moving no longer keep reporting in, and those that are moving are combined into one packet. The same 40 cars send 2 packets per second when parked and 20 when running.

We also dealt with the stutter when a train enters a new area. A train with a player on board loads the chunks ahead of it in advance, and the server no longer stops to wait for track that hasn't loaded yet.

## Where the limits are

Optimization is never finished.

With a shader pack, most of the work of drawing the picture is no longer RTM's, so there's only so much we can do. And if a pack's script changes something every single tick, there's no way for us to save that work either.

Having changed this much, we may also have caused new problems.\
If something looks off, first enter `/rtmrender all off` to see whether an optimization is behind it, then let us know through [Issues](https://github.com/C-TREC/RealTrainMod-Reborn/issues) or [Discord](https://discord.gg/3qvEsjW64r). You can also turn off each one separately; see [All Settings](config.md#picture-and-performance).

If you want your own packs to run more smoothly, see [Making Add-on Packs](pack-making.md#making-models-run-more-smoothly).

Finally, thank you to every friend who sent us log files and helped us test again and again. Some problems never showed up on our computers, and we only found them because of you.

---

The numbers on this page come from the computer we develop on (RTX 3070 Ti). The location, resolution and render distance differ from one to the next, so they can't be compared with each other, and your results will depend on your computer and your packs.
