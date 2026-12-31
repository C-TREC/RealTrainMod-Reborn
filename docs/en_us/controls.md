# Controls and Keys

Previous: [About Optimization](performance.md) | [Home](../../README.en.md) | Next: [Converting Old Worlds](world-conversion.md)

You can change every key under "Controls → Key Binds". The keys below are the defaults.

## Driving a train

Right-click a bogie with an empty hand to get on, and press sneak to get off.

| Key | Action |
|---|---|
| S or D | Master controller +1: accelerate |
| W or A | Master controller −1: slow down, brake |
| ↑ / ↓ | Reverser: forward / backward |
| Jump + A / D | Open or close the left / right doors |
| P | Horn |
| I | Onboard announcement (chime), switch with ← / → |
| , (comma) | ATS confirm |
| 5 | Emergency brake |
| L | Turn the headlights on or off |
| H | Switch between high and low beam |
| E (inventory key) | Open the control panel |

Left and right doors are as seen from the cab, and they won't open while the train is moving.\
There are also keys for raising and lowering the pantograph, switching the destination display and opening the RTM settings. They're unbound by default, so set them yourself if you need them.

S speeds up and W slows down. It's easy to mix them up at first, but that's how RTM has always worked.

If a signal shows stop while the train is still moving, the train stops by itself unless you press ATS confirm within about 5 seconds.

## Driving with a controller

RTMR supports ZUIKI's one handle controllers, the ones made for Densha de GO!! on the Switch. Plug it into the computer by USB and it works, with nothing else to install.

Once you move the lever after getting on, the train follows it. Until then nothing moves by itself.\
The keyboard keeps working, so you can use both.

The train takes the notch the lever stands at, and EB is always the emergency brake.\
If the train has fewer notches than the controller, the extra positions all count as its highest one. If it has more, they are spread evenly over the lever.

| Controller | Action |
|---|---|
| A | Horn |
| B | ATS confirm |
| X | Onboard announcement (chime), switch with D-pad ← / → |
| Y | Open or close the control panel |
| L / R | Open or close the left / right doors |
| D-pad ↑ / ↓ | Reverser: forward / backward |
| ZR | Turn the headlights on or off |
| + | Switch between high and low beam |
| − | Raise or lower the pantograph |

You can change the buttons under `trainControllerButtons` on the RTM config screen. That page also shows whether the controller was found.\
ZL is the only one you can't use, because the controller keeps sending it while the lever is at EB.

The server also needs 0.3.11 or later for the lever to work.

## Coupling and uncoupling

Click the bogie at one end of a car with a crowbar to enter coupling mode. Click it again and the train slowly moves in that direction, and couples when it touches another car.\
If that end is already coupled, clicking it uncouples the cars.

To place a whole train at once, we recommend the [Formation Tool](features.md#formation-tool).

## Formation Tool

| Input | Action |
|---|---|
| Right-click in the air | Open the formation screen |
| Right-click a rail | Place the formation |
| Middle-click a train | Read that train into the tool |
| ← / → | Previous / next car |
| Ctrl + D | Copy this car |
| Delete | Remove this car |

## Signal flags

Hold the middle mouse button with a flag in hand to open the wheel, move to the action you want and let go.

## Laying track

1. Put one Marker at each end. By default they can be up to 64 blocks apart, with a height difference of up to 8 blocks.
2. Right-click one of the markers with a rail in hand.

You can change these distances with `GeneratingDistance` and `GeneratingHeight` in the settings. We recommend no more than 256.\
For turnouts, crossovers and adjusting curves, the in-game RTM Guide has a complete tutorial.

## MCTE

| Key | Action |
|---|---|
| K | Menu |
| M | Switch mode |
| C / X / V | Copy / cut / paste |
| B | Fill |
| N | Clear |
| Z | Undo |
| Delete | Delete |
