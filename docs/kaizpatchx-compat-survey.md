# KaizPatchX → AppleExtended compatibility survey (for the 1.20.4 Fabric port)

Scope: what 1.7.10 KaizPatchX (K) packs and worlds depend on that AppleExtended (A) logic does not provide, or provides differently.

- **K** = `ReplayMod_RTM/KaizPatchX/src/main/java` (KaizPatchX 1.10.4, `RTMCore.VERSION = "1.7.10.41 KaizPatchX/…"`, K `jp/ngt/rtm/RTMCore.java:39`)
- **A** = `AppleExtended/src/main/java` (+ `fixrtm/src/main/java`; `VERSION = "2.4.24"`, A `jp/ngt/rtm/RTMCore.java:46`)

Where the data came from:
- **JSON:** 412,751 key rows from 250 pack archives on the 5 servers. They were read straight out of the zips by a scratch tool (`scratchpad/JsonKeys.java`, output in `jsonkeys.tsv` / `jk17.tsv`). The KaizPatchX jars themselves were excluded from the counts.
- **JS:** the 1,740 extracted scripts.
- **Not covered:** archives that contain only nested zips, or are plain folders, were not opened. That is 48 of the 298 inventory entries. The real counts can only be higher.

Counts mean JSON files or JS files in packs on the four 1.7.10 servers (自撞地圖, Toukou, Asagirian, 二代目), unless stated otherwise.

---

## Priority list (most impactful first)

| # | Issue | Scale | Fix in port |
|---|---|---|---|
| 1 | Seats: `slotPos` (K) vs `seatPosF` (A) JSON key | 177 ModelTrain/Vehicle JSONs in 12 packs lose every seat; 25 more fall back to the old `seatPos` | Read `slotPos` as an alias of `seatPosF` |
| 2 | World data: transponder entity and installedObject meta 24 (Transponder in K = Mechanism in A); slope rails `LRLBase/LRLCore` + `TERailSlope*`; `markerStraight/markerVoid`; `TEConnector`; DataMap `Namespace`/`List` entries | Every K world that used them | Remap table during world conversion |
| 3 | Script API missing in A (unguarded 1.7.10 calls): `getModelSet()`, `getTrainState(int)`, `syncTrainStateData`, `TrainStateType.State_*`, `setGettingPower`, `VecHelper`, the 4-argument `getRailFromCoordinates`, `GLHelper.generateGLList()` | about 20 packs, including the user's own StopMarkerLED, 寒玥私人測試包1, and 10010 TIMS | Add thin alias methods and classes |
| 4 | Render pipeline differences: pass 253 outline, lights and rollsign moved to Forge pass 1, `cfg.offset` applied to signals and machines, `useCustomColor` tint, rail static display-list timing and sampling | Visible on many packs; offset bug confirmed in MasaFumikiriPack (51 signal JSONs moved by ±0.15 to 0.26 m) | Decide per item; see section 3 |
| 5 | K-only JSON fields: `sound_CpFin` / `sound_Notch` / `sound_Reversal`; `customForm`; DataMap List values | 106 + 14 + 14 files; `customForm` appears only in K's built-in transponder JSONs | Add the fields (cheap) |
| 6 | Version detection: `Loader.isModLoaded("fix-rtm")` and `indexOf("2.x")` checks | 14 scripts take the fixRTM path only if `fix-rtm` reports as loaded | Make the Loader shim return true for "fix-rtm" |
| 7 | ATSAssistMod API (`jp.kaiz.atsassistmod.api`, a separate KaizPatchX-ecosystem mod) | 3 packs import it; `E233 and E133_v3.96` calls it with no guard | Stub `TrainControllerClientManager.getTCC` → null |

---

## 1. Config (JSON) fields

How the comparison was made: I extracted the non-static fields of every class in K `jp/ngt/rtm/modelpack/cfg/*` and `modelpack/texture/*`, and in A `jp/ngt/rtm/modelpack/cfg/*`, then compared the two lists. Gson silently ignores unknown keys, so a K-only key does nothing on A, and an A-only key that 1.7.10 packs already contain *starts doing something* on A.

### 1a. K-only fields (accepted by K, ignored by A)

| Field | K location | 1.7.10 pack usage | Effect on A |
|---|---|---|---|
| `slotPos` (float[][] {x,y,z,type}) | K `cfg/VehicleBaseConfig.java:104`, init `:127-139`. A uses `seatPosF` instead (A `cfg/VehicleBaseConfig.java:54`). | **626 files.** 449 also carry `seatPosF` (8 of those differ in seat count: 10010型_TIMS試作, RTM-Taiwan_TRA-v1.0, RTM-Toukou_Train-v2.4). **177 files carry `slotPos` only.** 25 of them also have the old int `seatPos` (1/16-block units) and convert; the other 152 end up with **no seats**. | Affected packs: 寒玥的私人測試包1 (106 files), E259-1.7.10 (26), 6R_EF510 (9), 6R_EF64 (9), E233 and E133_v3.96 (8), BR2000_V1.5 (4), BR2000v1.4.9 (3), E231・E233系湘南色パック (4), [RTM]BarusKeikyu_v2.0.3 (3), Advanced_Rails (3), LEDInCarGuidanceSystem (1), [rtm_addon]org-BusSet (1). `slotPos` is the original 1.7.10 RTM name (it was already in K's first commit), not a KaizPatchX addition. |
| `sound_CpFin`, `sound_Joint`, `sound_JointReverb` | K `cfg/TrainConfig.java:105-107,136-138` (commit 0c86127) | `sound_CpFin`: 106 files, all in 寒玥的私人測試包1 (Toukou server). `sound_Joint` / `sound_JointReverb`: 0. | A plays the hard-coded default compressor and joint sounds. |
| `sound_Notch`, `sound_Reversal` | K `cfg/TrainConfig.java:108-109,139-140` (commit 3fb01a3) | 14 files each, all in [RTM]JRwest207Pack_bw (Asagirian server) | No notch or reverser click sounds. |
| `customForm` (DataFormConfig: `title`, `columns`, `fields[].key/label/text/row/column/rowSpan/columnSpan`) | K `cfg/MachineConfig.java:25`, `cfg/SignalConfig.java:19`, `cfg/DataFormConfig.kt`, `DataFormValidator.kt` | **0 user packs.** Only K's own `ModelMachine_Transponder_01/Debug.json` and K's `RevolvingLight_Red` example use it. | Only the data-form GUI is lost. Low priority. |
| `defaultValues[].elementType/values/minItems/maxItems` (List DataMap type) | K `cfg/ResourceConfig.java:60-87`, `state/DataType.kt:17` | 0 user packs (only the KaizPatchX jar uses it) | None for now. |
| `displayName` (texture/signboard) | K `texture/TextureProperty.java:18` | 0 | None. |

There are no field-name differences in RailConfig, WireConfig, ConnectorConfig, OrnamentConfig, NPCConfig or SignBoard (K `texture/SignBoardProperty.java` and A `cfg/SignboardConfig.java` have the same fields).

### 1b. A-only fields that 1.7.10 packs already contain (they start having an effect on A)

| Field | A location | Usage in 1.7.10-server packs | Note |
|---|---|---|---|
| `seatPosF` | A `cfg/VehicleBaseConfig.java:54` | 455 files. K ignores it and uses `slotPos`. | When both keys are present A uses `seatPosF`. In 8 files the two differ, so the seat layout changes. |
| `vibration` | A `cfg/VehicleConfig.java:60`, used at `entity/vehicle/EntityVehicle.java:192-195` | 41 files: NGTO Builder (all versions), SuperRailBuilder3/X, NPCCarsPack | Vehicles start vibrating on A where they did not on K. |
| `collisionParts` | A `cfg/ModelConfig.java:62` | 21 files: RTM-Toukou_Train-v2.4, [RTM] TR-EMU800 (both) | Collision parts become active on A. |
| `maxSignalLevel` | A `cfg/SignalConfig.java:36,78-90` | 0 | — |

### 1c. Same name, different semantics or defaults

- **`offset` on non-vehicle models.**
  - K applies `ModelConfig.offset` only to vehicles (K `entity/vehicle/RenderVehicleBase.java:60`); no other code reads it.
  - A applies it to every non-bogie model in `ModelObject.render` (A `render/ModelObject.java:164-167`).
  - MasaFumikiriPack_1.3 has 436 ModelSignal JSONs with `offset`; values seen include `[±0.15,0,0]` and `[0.26,0,0]`. RTM_TaiwanTRAMachinePack v1.7/1.8 has 62, all `[0,0,0]`.
  - Effect: on A, crossing signals in MasaFumikiriPack are shifted sideways.
- **`useCustomColor`.**
  - K never tints with it.
  - A tints `IResourceSelector` models with `ResourceState.color` (A `render/ModelObject.java:169-184`).
  - 634 files set it to `true` (connectors, wires, machines such as hojyo_CityScenerySet, GrilledBeefPack and kurakyu_stepboardpack2.0).
  - There is no visible change while the color is the default white. It does matter once a world's TileEntity NBT carries a color.
- **`TrainConfig.maxSpeed` validation.**
  - K resets it to the default when `!notDisplayCab && length != 5` (K `cfg/TrainConfig.java:154`).
  - A resets it only when `length < 5` (A `cfg/TrainConfig.java:108`).
  - The only non-5 arrays in user packs are length 2 (NGTO/SRB builders; both forks reset them) and length 10 with `notDisplayCab` (寒玥1; both forks keep them). **No observed difference.**
- **Vehicle sound paths.** A normalises `sound_*`/`sound_Announcement` through `fixSoundPath` when the config loads, and defaults the ATS chime/bell to `rtm:sounds/train/ats*.ogg` (A `cfg/VehicleBaseConfig.java:57-74`). K resolves them at play time. Equivalent for well-formed paths.
- **Signal value `-1`.** K's `State_Signal` range is −1..127 (K `entity/train/util/TrainState.java:48`). A clamps to 0..127 (A `TrainState.java:90`), so the "ATS confirmed" value −1 does not survive.

## 2. Script API (KaizPatchX / 1.7.10 members that pack JS calls and A lacks)

How the comparison was made: I extracted the method names and arities declared in each source tree, then intersected them with the `.name(` calls and `.name` member reads found in all 1,740 scripts. Generic JS and vanilla Minecraft names were filtered out by hand.

**About guards.** `VERSION` is checked in 147 packs:
- 506× `indexOf("1.7.10")`
- about 305× each `"2.0"`/`"2.1"`/`"2.2"`/`"2.4"`
- 97× `"KaizPatch"`, 72× `"KaizPatchX"`

Our 1.12-style VERSION therefore takes the 1.12 branch wherever one exists. The rows below are the calls that run **without** such a branch, or where the 1.12 branch drops a feature.

| API (K location) | A status | Usage | Guarded? |
|---|---|---|---|
| `entity/tile.getModelSet()` (`EntityVehicleBase`, `TileEntity*`; 1.7.10 API) | Missing. A uses `getResourceState().getResourceSet()`. | 52 files / 17 packs | **Unguarded:** TM_G1000 pack Ver2.0 (4 render scripts); 寒玥的私人測試包1 (`Render_shinkeisei_*`, 8 files); TrainSpawner and TrainSpawner_Toukou_Edition (`server_trainSpawner_formation.js:301,387`, together with `new EntityTrain(world,"")`). **Guarded:** E259-1.7.10, hi03ExpressRailway (`isKaizPatch ? getModelSet : getResourceSet`), RYN_Specular_Keikyu1017, NGTO_Builder (`isOldVer ? …`). E259's `maxBrakeNotch` falls back to the constant 8 on the non-KaizPatch path. |
| `EntityTrainBase.getTrainState(int)` → TrainState (K `entity/train/EntityTrainBase.java:1102`) | Missing | CKS_DC40pack_1.1.1 (`Render_kiha40/47.js:427`) | Guarded by a 1.7.10 check, with an else branch. |
| `EntityTrainBase.syncTrainStateData(int,byte)` (K `:1116`, sends PacketSetTrainState) | Missing | 10010型_TIMS試作 `TIMS_E233.js:262` (user pack); K's own `TransponderSignal.js` | **Unguarded.** The door command from the cab UI is lost. |
| `TrainState.TrainStateType.State_Door/State_Light/…` (K `TrainState.java:45-59`) | Renamed to `Door/Light/Role/InteriorLight` (A `TrainState.java:71-100`). The numeric ids are identical (0,1,2,4,5,6,7,8,9,10,11). | 500_full_v_v20231009 (`500_by8492/render_function.js`; it re-declares the enum itself) | Only in K's own scripts. Raw `getTrainStateData(n)` (1,000+ calls, ids 0–11) works on both. |
| `TileEntityMachineBase.setGettingPower(boolean)` (K `block/tileentity/TileEntityMachineBase.java:76`) | Missing; A has the public field `isGettingPower` (A `:42`) | **StopMarkerLED (user's own pack)** `ServerStopMarkerLED.js:23` | **Unguarded** |
| `jp.ngt.ngtlib.math.VecHelper.rotateAroundY(x,y,z,deg)` (K `ngtlib/math/VecHelper.java:15`, 1.7.10 base) | Class missing | RTM-JTW_platform_door_1G_v1.2 (`Render_APSD_1G.js:178`); TM_G_PlatformDoorPack_1.0 (`Render_PD_Ginza/Gueno.js:74`) | **Unguarded.** It is called before the version check in the same function. |
| `TileEntityLargeRailBase.getRailFromCoordinates(world,x,y,z)` (K `rail/TileEntityLargeRailBase.java:118`) | A takes 5 arguments, with `minY` (A `:114`) | NPCCarsPack `server_NPCBus.js:73` (**unguarded**); TrainSpawner and hi03CatenaryPack (wrapped in an `isOldVer` helper) | Partly guarded |
| `GLHelper.generateGLList()` with no arguments (K `ngtlib/renderer/GLHelper.java:74`) | Only `(GLObject)` exists (A `:94`) | 9 files: 600VsRailPack_toukou_point, NGTO_Builder, hi03ExpressRailway | All guarded (`isOldVer ? … : generateGLList(null)`) |
| `RailMap.getRailBlockList(RailProperty)`, `jp.ngt.rtm.rail.util.RailProperty`, `jp.ngt.rtm.RTMConfig`, `RTMRail.largeRailCore0/largeRailBase0` (1.7.10 base) | A uses `ResourceStateRail` and `largeRailCore` | SuperRailBuilder3 (3 versions), SuperRailBuilderX | SRB3 is guarded by `isOldVer` (about 30 VERSION checks). SRBX ships per-target code (`__targets__/{kaizpatch,mc1710,mc1122,appleextended}`), and its appleextended target calls `jp.apple.appleextended.rail.util.RailChunkSectioner` (A has it). |
| `jp.kaiz.kaizpatch.rtm.rail.util.RailChunkSectioner/RailMapSection`, `TileEntityLargeRailSectionCore` | A has equivalents under `jp.apple.appleextended.rail.*` | SuperRailBuilderX `__targets__/kaizpatch` only | Selected by target, so fine as long as the AE classes are ported. |
| `jp.kaiz.kaizpatch.compat.AngelicaCompat.transformScript` + `com.gtnewhorizons.angelica.glsm.GLStateManager` | Missing | 10010型_TIMS試作, AR1000_V2.4, BR2000_V1.5 (`RTMBodyMotion*.js`, user packs) | Wrapped in try/catch, so harmless |
| `jp.kaiz.atsassistmod.api.TrainControllerClientManager.getTCC(entity)` (from the ATSAssistMod mod, not KaizPatchX itself) | Missing | `importPackage` in 10010型_TIMS試作, E133-NL_v1.0, E233 and E133_v3.96 (×2) | **E233 and E133 `Render_script_jre233_mi.js:772` calls it unguarded**, so the TASC panel throws. Stub it to return null. |
| `Loader.isModLoaded("fix-rtm")` (`net.minecraftforge.fml.common.Loader`) | It is a Forge class; our port has to shim it | 14 scripts in NGTO_Builder Wire, SuperRailBuilder3, RTMApiCompat | `isKaizPatch \|\| isFixRTM` gates features such as push-offset placement and wire options. Return true so the scripts take the A/fixRTM path. |
| `Keyboard.isKeyDown/KEY_*` (LWJGL2) | Present on both forks, but **absent on 1.20.4 (LWJGL3)** | 99 files / 33 packs | E233 uses different key codes on KaizPatchX (201/209 vs 200/208). We need an LWJGL2 key-code shim. |

**DataMap.** K adds namespaced keys (`"ns:key"`, `namespace(ns)` views) and List values (`getList/setList/getArray/setArray`) (K `modelpack/state/DataMap.kt:150,175-177,244-325`). **No user pack calls them.** The `setList` hits were NGTO/SRBX's own `UndoManager.setList`. They matter only for world NBT (see section 4).

**Shared names that turned out fine:** all `renderClass` values in user scripts are standard (353 Vehicle, 331 Machine, 124 Rail, 92 Wire, 75 Signal, 46 Ornament, 13 NPC, 6 Mechanism, 3 Firearm). A's hard-coded renderer list (A `render/RTMRenderers.java:38-61`) covers all of them. K's `DynamicRailPartsRenderer` is never referenced. `Vec3.rotateAroundX/Y/Z` take degrees on both. `getTrainStateData/setTrainStateData(int)`, `renderLightEffect`, `getDoorMovement*`, `getPantographMovement*` and `getWheelRotation*` are equivalent (A `entity/vehicle/EntityVehicleBase.java:714-729`; renderer comparison in section 3).

## 3. Implicit behaviour differences (render, sound, signal)

1. **Lights and rollsigns move to the translucent pass; pass 253 reaches scripts.**
   - K, Forge pass 0: body, then the light passes 2/3/4 via `renderLight`, then the rollsign (K `entity/vehicle/RenderVehicleBase.java:88-127,168-232`). Forge pass 1: transparent only.
   - A, Forge pass 0: body only. Forge pass 1: transparent, light, rollsign and **OUTLINE (253)** while the player aims at an action part (A `render/ModelObject.java:186-199`, `RenderVehicleBase.java:122-136,301-307`).
   - 303 script files in 91 packs test `pass != 0` / `pass > 0`. In A they draw their light parts a second time during the outline pass.
   - A also adds a per-car light gradient, body sway and `getVehicleYOffset` (A `RenderVehicleBase.java:72,80-88,199,286`). None of this exists in K.
2. **Rail static rendering.**
   - K compiles `renderRailStatic` into a display list. While compiling it passes `-origin` as x/y/z, replays the list at `x+origin`, and recompiles only when the geometry or brightness changes (K `render/RailPartsRenderer.java:67-88,160-184,232-261`; `Parts.java:55-56`).
   - A calls the script every frame with the real x/y/z and swallows errors (A `render/RailPartsRendererBase.java:60-80,99-165`).
   - The final position is the same for scripts that use the coordinates they are passed. What differs: animation and time-based logic placed in `renderRailStatic` is frozen in K but live in A, and K throws where A stays silent.
   - Sampling also differs. K uses `max(length*2, minimumSplit)` and passes *global* indices across sectioned rails (K `RailRenderGeometry.kt:15-55`, `RailRenderSampling.kt:98-113`, `RailPartsRenderer.java:484-494`). A passes per-map `(int)(length*2)` with local indices (A `RailPartsRendererBase.java:172-202,276-286`).
   - Effect: `pos % n` patterns (sleepers, poles) shift at section seams. 106 files in 24 packs implement `renderRailStatic`, and 110 files in 25 packs implement `shouldRenderObject` (e.g. 600VsRailPack2, Advanced_Rails, AX_rail, hi03 rails).
3. **Signals.**
   - Transform order: K is offset → scale → roll(Z) → pitch(X) → yaw (K `electric/RenderSignal.java:26-38`); A is offset → yaw → X → Z → scale (A `electric/RenderSignal.java:41-55`). The result differs only for rotated *and* scaled signals.
   - K's `SignalPartsRenderer` has `getPitch/getRoll` (K `:28-47`); A lacks them. Only RTM-Machine-v2.0 calls them (5 files, together with A's own jar).
   - Signal level handling: `parseLightParts` and the lit/unlit logic are identical (K `modelset/ModelSetSignal.java:24-54`, A `cfg/SignalConfig.java:78-90`).
   - Plus the `offset` change from section 1c.
4. **Sound scripts.** The entry point is the same (`onUpdate(su)`). Differences in `SoundUpdaterTrain`:
   - ATS chime: K plays it on the control car only (K `sound/SoundUpdaterTrain.java:37`); A plays it on every moving car (A `:49`).
   - `getNotch()` with no formation: K returns the car's own notch; A returns 0 (K `:114-117`, A `:124-127`).
   - `getMaxSpeed()`: K uses the last element; A uses `[4]`. Same result for 5-notch trains.
   - `stopAllSounds` clears the tracking list only in A.
   - 221 files in 27 packs use these.
5. **MachinePartsRenderer helpers.**
   - `rotateVec`: in-place in K (K `:108`), returns a new value in A (A `:129`). No user script calls it.
   - `getLightPos`: returns a shared static array in A.
6. **Script engine.** Same on both: Nashorn ES6 + `mozilla_compat` (K `ngtlib/io/ScriptUtil.java:40-59`, A `:61-78`), and `//include` is handled the same way. K rewrites GL calls through Angelica only when Angelica is installed.

## 4. KaizPatchX-only blocks, items, entities and world data

Ordered by world impact:

1. **Transponder.**
   - Entity `RTM.E.Transponder` (K `entity/EntityTransponder.kt:15`, registered at `RTMEntity.java:29`), `MachineType.Transponder`.
   - Item `rtm:installedObject` **meta 24** = TRANSPONDER (K `item/ItemInstalledObject.java:229,405`). **In A, meta 24 is MECHANISM** (A `item/ItemInstalledObject.java:386`), so transponder items silently turn into mechanisms.
   - Built-in `ModelMachine_Transponder_01/Debug.json` and `TransponderSignal.js` (K resources).
2. **Slope rails.** Blocks `rtm:LRLBase/LRLCore` (+ `_i`), tile entities `TERailSlopeBase/TERailSlopeCore` (NBT `slopeType`), `RailMapSlope` (K `RTMRail.java:35-36,51-52,62-72`). These are 1.7.10 base RTM; A has none.
3. **Marker variants.** `rtm:markerStraight` (type 10) and `rtm:markerVoid` (type 11) (K `RTMBlock.java:118-119,175-176`; A `rail/BlockMarker.java:503-505` has STANDARD/SWITCH only).
4. **Connector tile entity.** A single `TEConnector` (K `block/tileentity/TileEntityConnector.java:8`) vs A's `TEConnectorIn/Out` (A `RTMBlock.java:136-137`). Needs remapping by block meta.
5. **DataMap NBT.** K writes a `Namespace` string per entry and a `List` type (`Data`, `ElementType`) (K `state/DataMap.kt:30-65`, `DataEntryList.kt:31,53-54`). A ignores the namespace and drops List entries (A `state/DataMap.java:55-80`).
6. **Rail section cores** (`TERailSectionCore`, meta 1 core). **Compatible:** the NBT layout is identical (K `kaizpatch/rtm/rail/TileEntityLargeRailSectionCore.kt:68-123`, A `jp/apple/appleextended/rail/TileEntityLargeRailSectionCore.java:118-190`). A lacks `RailTransitionResolver.kt` and the option to disable auto-splitting.
7. **Other K-only features:**
   - data-form GUI and packets (`PacketDataForm.kt`, `PacketDataMap.kt`)
   - marker height item setting (`PacketMarkerItemSettings.kt`)
   - rider seat type 4 "standing" (`EntityFloor.shouldRiderSit`, commit f3e7f99); no user pack uses type 4
   - `/rtm delRidingFormation|flip`
   - NPC server scripts, train auto-concatenation, cab direction, and wrench "rail → marker"
   - roll/pitch/scale on installed objects; possible extra ornament/machine TE NBT, not verified
8. **Registry names differ across the board** (1.7 camelCase `rtm:LRCore`/`ticketVendor`/`RTM.E.ATC` vs 1.12 snake_case `rtm:large_rail_core`/`ticket_vendor`/`rtm:atc`, A `RTMEntity.java:41-68`). Most tile entity string ids (`TERailCore`, `TESignal`, …) are the same, so a full block/item/entity remap table is needed regardless.
9. **K jar resources missing in A:**
   - `ModelTrain_223h/_223h_am/_223nd.json`, `ModelTrain_o220.mqo`
   - `ModelMachine_Point01.mqo`, `ModelMachine_TicketVendor.mqo`, `Model_ScaffoldStairs.mqo`, `Model_Explosion*.mqo`
   - `Flag_Ukraine.json`
   - Worlds that placed these built-in models need them shipped.

## Suggested port actions (cheap → expensive)

1. Accept `slotPos` as an alias of `seatPosF` when A's field is null (with `seatPos` as the third fallback). Add the K sound fields `sound_CpFin`, `sound_Joint`, `sound_JointReverb`, `sound_Notch` and `sound_Reversal` to TrainConfig.
2. Add K-API aliases:
   - `getModelSet()` on entities and tile entities
   - `getTrainState(int)` and `syncTrainStateData(int,byte)`
   - `TrainStateType.State_*` static aliases
   - `TileEntityMachineBase.setGettingPower`
   - `ngtlib.math.VecHelper`
   - the 4-argument `getRailFromCoordinates` and the no-argument `GLHelper.generateGLList`
3. Add shims: `Loader.isModLoaded("fix-rtm") = true`, an LWJGL2 `Keyboard` facade, and an ATSAssistMod stub.
4. Decide on render semantics:
   - Skip `cfg.offset` for signals and machines in "1.7.10 pack" mode (MasaFumikiriPack).
   - Do not pass OUTLINE to scripts, or pass it only to packs that opted in.
   - Keep K's sampling behaviour (global indices) for sectioned rails.
5. World converter: transponder entity and meta 24, slope rails, marker 10/11, `TEConnector`, DataMap `Namespace`/`List`, and the full ID remap.
