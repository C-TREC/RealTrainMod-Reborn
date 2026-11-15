# 1.12.2 block metadata → 1.20.4 BlockState (RTM registry skeleton)

Registry names are unchanged (`rtm:<name>`). Every RTM block implements `jp.ngt.ngtlib.block.ILegacyMetaBlock`
(`getStateFromMeta` / `getMetaFromState`, same code as 1.12), so the world converter can call
`BlockUtil.getStateFromMeta(block, meta)` for a 1:1 mapping instead of re-implementing this table.

- **`meta`** = `IntegerProperty("meta", 0..15)` declared by `BlockCustomWithMeta` / `BlockContainerCustomWithMeta`.
  `getStateFromMeta(m)` = `meta=m & 15`, `getMetaFromState` = the value. All 16 values exist even where RTM uses fewer.
- **none** = no state property (1.12 had none either; meta 0 → default state).
- **`light`** = `IntegerProperty("light", 0..15)` (`jp.ngt.ngtlib.block.LegacyLight`) on blocks whose 1.12 light value came
  from the tile entity (`getLightValue(state, world, pos)`): crossing, light_block, point, turnstile, ticket_vendor, speaker
  (BlockMachineBase), signboard, fluorescent. Not part of the 1.12 meta: `getStateFromMeta` gives light 0 and the tile
  entity sets the 1.12 value on its first server tick.

| block | 1.12 meta use | 1.20 property |
|---|---|---|
| iron_pillar, steel_material, station_core, flag, linepole, framework, plant_ornament, mechanism, converter_core, converter_base, paint, decoration | – | none |
| fire_brick | 0 (unused) | meta |
| hot_stove_brick | 0–15 temperature (random tick, block color) | meta |
| steel_slab | 0–15 heat (cools by random tick) | meta |
| slot | facing, see below | `facing` (DirectionProperty, 6 values) |
| marker, marker_switch | 0–3 straight facing, 4–7 diagonal facing, 8 = fixRTM merged marker | meta |
| signal_converter | 0–4 SignalConverterType (RSIn, RSOut, Increment, Decrement, Wireless) – selects the BE class | meta |
| train_workbench | 0 RTM workbench, 1 rail workbench | meta |
| moving_machine | 0 moving machine, 1 vehicle generator | meta |
| effect | effect type, 2 = atomic bomb (`RTMCore.ATOMIC_BOM_META`) | meta |
| fluorescent | installed-object damage (0 glass, 2 broken/flicker) | meta |
| insulator, light_block, signboard, speaker | attached side 0–5 (EnumFacing index) | meta |
| connector | 0–5 input (side), 6–11 output (side + 6) – selects the BE class | meta |
| signal | meta of the block the signal replaced (restored on break) | meta |
| turnstile | 0–3 facing | meta |
| mirror | Mono_Panel: face 0–5 (shape) | meta |
| mirror_cube | Hexa_Cube: alpha 0–15 | meta |
| crossing, point, ticket_vendor, rrs, pipe, scaffold, scaffold_stairs | 0 (WithMeta base, unused) | meta |
| large_rail_base, large_rail_switch_base, large_rail_switch_core, turntable_core | 0 (unused) | meta |
| large_rail_core | 0 normal core, 1 AppleExtended section core – selects the BE class | meta |

**slot** (1.12 `BlockSlot`): `getStateFromMeta`: 1 → EAST, 2 → WEST, 3 → SOUTH, 4 → NORTH, 5 → DOWN, anything else → UP;
`getMetaFromState` = EnumFacing index (DOWN 0, UP 1, NORTH 2, SOUTH 3, WEST 4, EAST 5). The two are not inverse in
1.12 either (a 1.12 save stores the index, which reads back through the first mapping); the converter must use
`getStateFromMeta`, exactly as 1.12 did when loading the chunk.

**Not registered yet** (Forge fluids, `RTMFluid`): furnace_fire, exhaust_gas, pig_iron_l, steel_l, slag –
1.12 meta = Forge `BlockFluidBase.LEVEL` 0–15. Needs a Fabric fluid design first.

## Tile entity ids

1.12 `GameRegistry.registerTileEntity(clazz, "TESignal")` stored `id: "minecraft:tesignal"` (no domain → minecraft).
1.20 registers the same key, lower-cased, under `rtm:` (`rtm:tesignal`). Converter: `minecraft:<key>` → `rtm:<key>`
for these keys:

fluorescent, teinsulator, tesignal, tecrossinggate, teconnectorin, teconnectorout, tesc_rsin, tesc_rsout, tesc_inc,
tesc_dec, tesc_wireless, terailroadsign, teturnstile, tepoint, tesignboard, tetrainworkbench, teticketvendor,
temirror, testation, temovingmachine, telight, tespeaker, temechanism, tepipe, teconverter, teconvertercore,
teslot, tescaffold, tescaffoldstairs, tepaint, teflag, tepole, teplantornament, tedecoration, teeffect,
terailbase, terailcore, terailsectioncore, terailswitchbase, terailswitchcore, teturntablecore, temarker.

BE NBT keeps the 1.12 layout (`TileEntityCustom.writeToNBT` also writes `id/x/y/z` like 1.12). Partially ported
BEs keep unknown 1.12 keys unchanged (passthrough, `TileEntityCustom.copyLegacyData / writeLegacyData`).

## Items

1.12 item metadata = the stack `Damage` value. 1.20 keeps it in the stack tag `Damage`
(`ItemUtil.getMetadata / create`); a converted stack needs `tag.Damage = <1.12 damage>` (omit when 0).
Model-pack items keep their 1.12 NBT (`tag.State` = ResourceState compound; ItemDecoration `tag.ModelName`;
fixRTM offset keys `yaw`, `offsetX/Y/Z`).
`ItemUtil.writeToNBT` (RTM's own inventory format) now writes the item id as a registry-name string instead of the
1.12 numeric id; old numeric ids need the converter.

## Assets

`tools/gen-builtin-assets.sh` generates `assets/rtm/blockstates`, `assets/rtm/models/{block,item}` and
`assets/minecraft/atlases/blocks.json` from the 1.12 built-in assets (textures stay in `rtm_builtin`, served by the
bridge). Item subtypes use the `rtm:meta` item property (meta / 1024) in model overrides. TESR blocks use an
invisible model (particle = missingno, as 1.12's empty state mapper) and `builtin/entity` items.
Known: `fix-rtm:generated/items/item_test_train` is generated at runtime by fixRTM (not ported); 1.12 texture refs
`items/itemMirror(Block)` / `items/bucket_lava` are mapped to the existing `item_mirror(_block)` / vanilla
`item/lava_bucket`.
