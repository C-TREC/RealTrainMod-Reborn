package jp.ngt.rtm.compat.world.convert;

import jp.ngt.ngtlib.block.BlockUtil;
import jp.ngt.rtm.RTMCore;
import jp.ngt.rtm.block.BlockSlot;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Old RTM registry names -> 1.20.4 names.
 * <ul>
 * <li>1.12.2 (RTM / AppleExtended): {@code rtm:<snake_case>}, the same names this port registers.</li>
 * <li>1.7.10 (RTM / KaizPatchX): FML names {@code RTM:<camelCase>}; KaizPatchX also accepted the older spelling
 * {@code RTM:rtm:<name>} (K RTMCore#registerRtmPrefixed). Mapped to the 1.12 names, see docs/world-conversion.md.</li>
 * </ul>
 * {@code null} = no 1.20.4 equivalent (kept as a placeholder), {@link #DROP} = discarded on purpose.
 */
public final class LegacyIds {
    public static final String DROP = "";
    static final String MCTE_NS = "mcte";

    private LegacyIds() {
    }

    /** RTM namespaces: 1.7.10 "RTM", 1.12 "rtm" (+ fixRTM's test block "fix-rtm"), and MCTE (1.7.10 "MCTE", 1.12 "mcte")
     * which is ported with RTM: its registry paths are the same in both versions and in the port */
    public static boolean isRtmName(String name) {
        return name.startsWith("RTM:") || name.startsWith("rtm:") || name.startsWith("fix-rtm:") || isMcteName(name) || isAeName(name);
    }

    static boolean isMcteName(String name) {
        return name.startsWith("MCTE:") || name.startsWith("mcte:");
    }

    /**
     * AppleExtended 1.12 (separate @Mods "appleextended", "arse", "artpe"): train model block, ARSE sound blocks, ARTPE
     * formation maker / formation item. The port registers them under the same names (and tile entity ids), so they
     * map 1:1; their NBT is unchanged.
     */
    static boolean isAeName(String name) {
        return name.startsWith("appleextended:") || name.startsWith("arse:") || name.startsWith("artpe:");
    }

    /** AppleExtended 1.12 tile entity ids (registered with their own namespace, unlike RTM's minecraft:&lt;key&gt;) */
    static final Set<String> AE_TE_IDS = Set.of("appleextended:tile_train_model", "arse:sounder", "arse:tile_remover",
            "artpe:tile_train_placer");

    /** the 1.20 tile entity id of a key from {@link #rtmTileKey} */
    static String tileId(String key) {
        return key.indexOf(':') >= 0 ? key : tileNamespace(key) + ":" + key;
    }

    /** "RTM:rtm:LRBase" / "RTM:LRBase" -> "LRBase"; "rtm:large_rail_base" -> "large_rail_base" */
    static String path(String name) {
        String p = name.substring(name.indexOf(':') + 1);
        if (p.startsWith("rtm:")) p = p.substring(4);
        return p;
    }

    // ------------------------------------------------------------------ blocks

    /** 1.7.10 K block path -> 1.12 / port path (null: no equivalent) */
    private static final Map<String, String> K_BLOCKS = new HashMap<>();

    static {
        String[][] same = {
                {"marker", "marker"}, {"markerSwitch", "marker_switch"},
                {"fluorescent", "fluorescent"}, {"ironPillar", "iron_pillar"}, {"insulator", "insulator"},
                {"signal", "signal"}, {"crossing", "crossing"}, {"linePole", "linepole"}, {"connector", "connector"},
                {"signal_converter", "signal_converter"}, {"railroadSign", "rrs"}, {"turnstile", "turnstile"},
                {"point", "point"}, {"signboard", "signboard"}, {"trainWorkBench", "train_workbench"},
                {"ticketVendor", "ticket_vendor"}, {"mirror", "mirror"}, {"mirror_cube", "mirror_cube"},
                {"station_core", "station_core"}, {"moving_machine", "moving_machine"}, {"light_block", "light_block"},
                {"speaker", "speaker"}, {"fireBrick", "fire_brick"}, {"hotStoveBrick", "hot_stove_brick"},
                {"pipe", "pipe"}, {"slot", "slot"}, {"converterCore", "converter_core"}, {"converterBase", "converter_base"},
                {"steelSlab", "steel_slab"}, {"steelMaterial", "steel_material"}, {"scaffold", "scaffold"},
                {"scaffold_stairs", "scaffold_stairs"}, {"framework", "framework"}, {"paint", "paint"}, {"flag", "flag"},
                {"effect", "effect"}, {"plant_ornament", "plant_ornament"}, {"turntable_core", "turntable_core"},
                // Forge fluids: same names in 1.12, not registered in this port yet (placeholder until then)
                {"furnaceFire", "furnace_fire"}, {"exhaustGas", "exhaust_gas"}, {"pigIron_L", "pig_iron_l"},
                {"steel_L", "steel_l"}, {"slag", "slag"},
        };
        for (String[] s : same) K_BLOCKS.put(s[0], s[1]);
        // rails: LRBase = texture type 2, LRBase_0..5 = the old per-texture variants (texture is a rail property now)
        for (String suffix : new String[]{"", "_0", "_1", "_2", "_3", "_4", "_5"}) {
            K_BLOCKS.put("LRBase" + suffix, "large_rail_base");
            K_BLOCKS.put("LRCore" + suffix, "large_rail_core");
            K_BLOCKS.put("LRSBase" + suffix, "large_rail_switch_base");
            K_BLOCKS.put("LRSCore" + suffix, "large_rail_switch_core");
            // slope rails (TERailSlopeBase/Core): no 1.12 equivalent
            K_BLOCKS.put("LRLBase" + suffix, null);
            K_BLOCKS.put("LRLCore" + suffix, null);
        }
        // KaizPatchX / 1.7.10-only blocks
        for (String s : new String[]{"markerStraight", "markerVoid", "Variable", "powerUnit", "rsWire", "brickSlab", "brickDoubleSlab"}) {
            K_BLOCKS.put(s, null);
        }
    }

    /**
     * The 1.20.4 block name of an old RTM block name, null when there is none (placeholder), DROP for fixRTM's
     * test block.
     */
    public static String blockName(String legacyName, boolean is1710) {
        if (legacyName.startsWith("fix-rtm:")) return DROP;
        if (isMcteName(legacyName)) {
            ResourceLocation m = new ResourceLocation(MCTE_NS, path(legacyName));
            return BuiltInRegistries.BLOCK.containsKey(m) ? m.toString() : null;
        }
        if (isAeName(legacyName)) {
            ResourceLocation a = ResourceLocation.tryParse(legacyName);
            return a != null && BuiltInRegistries.BLOCK.containsKey(a) ? a.toString() : null;
        }
        String path = path(legacyName);
        String target;
        if (is1710) {
            if (!K_BLOCKS.containsKey(path)) return null;
            target = K_BLOCKS.get(path);
            if (target == null) return null;
        } else {
            target = path;
        }
        ResourceLocation rl = new ResourceLocation(RTMCore.MODID, target);
        return BuiltInRegistries.BLOCK.containsKey(rl) ? rl.toString() : null;
    }

    /**
     * 1.7.10 / 1.12 block + metadata -> state, as the old game read it from the chunk (1.12 getStateFromMeta).
     * KaizPatchX metadata that means something else in 1.12 is translated first (see docs/world-conversion.md).
     */
    public static BlockState blockState(String portName, String legacyName, int meta, boolean is1710) {
        Block block = BuiltInRegistries.BLOCK.get(new ResourceLocation(portName));
        if (block == Blocks.AIR) return Blocks.AIR.defaultBlockState();
        if (is1710) {
            String path = path(legacyName);
            switch (path) {
                case "slot":
                    // K: meta = EnumFacing index of the front side (K BlockSlot#onBlockPlacedBy); 1.12 reads its meta
                    // with a different table, so set the facing directly
                    return block.defaultBlockState().setValue(BlockSlot.FACING, Direction.from3DDataValue(meta % 6));
                case "turnstile":
                    // K: +4 = transient "open" bit (K BlockTurnstile), 1.12 uses meta & 3
                    meta &= 3;
                    break;
                case "fluorescent":
                    // K meta 2/3 = old broken / covered models (moved into the tile entity), 1.12 meta 2 = flickering
                    if (meta >= 2) meta = 0;
                    break;
                case "railroadSign":
                case "linePole":
                case "framework":
                case "scaffold":
                case "scaffold_stairs":
                    // K: rotation / model / colour of old tile entities (moved into the tile entity); unused in 1.12
                    meta = 0;
                    break;
                default:
                    if (path.startsWith("LR")) meta = path.startsWith("LRCore") ? meta : 0; // core: 1 = section core
                    break;
            }
        }
        return BlockUtil.getStateFromMeta(block, meta);
    }

    // ------------------------------------------------------------------ tile entities

    /** 1.12 tile entity keys (lower case) registered by this port under rtm: */
    static final Set<String> TE_KEYS = Set.of(
            "fluorescent", "teinsulator", "tesignal", "tecrossinggate", "teconnectorin", "teconnectorout", "tesc_rsin",
            "tesc_rsout", "tesc_inc", "tesc_dec", "tesc_wireless", "terailroadsign", "teturnstile", "tepoint",
            "tesignboard", "tetrainworkbench", "teticketvendor", "temirror", "testation", "temovingmachine", "telight",
            "tespeaker", "temechanism", "tepipe", "teconverter", "teconvertercore", "teslot", "tescaffold",
            "tescaffoldstairs", "tepaint", "teflag", "tepole", "teplantornament", "tedecoration", "teeffect",
            "terailbase", "terailcore", "terailsectioncore", "terailswitchbase", "terailswitchcore", "teturntablecore",
            "temarker");
    /** 1.7.10-only RTM tile entity keys */
    static final Set<String> K_TE_KEYS = Set.of("teconnector", "terailslopebase", "terailslopecore");
    /** MCTE tile entity keys (1.7.10 "TEMiniature", 1.12 "minecraft:teminiature"), registered under mcte: */
    static final Set<String> MCTE_TE_KEYS = Set.of("teminiature", "teminesweeper");

    /** namespace of a converted tile entity key */
    static String tileNamespace(String key) {
        return MCTE_TE_KEYS.contains(key) ? MCTE_NS : RTMCore.MODID;
    }

    /** the lower-case RTM key of an old tile entity id, or null when the id is not RTM's */
    static String rtmTileKey(String id, boolean is1710) {
        if (!is1710 && AE_TE_IDS.contains(id)) return id;
        String key;
        if (is1710) {
            key = id.toLowerCase(Locale.ROOT);
        } else {
            if (!id.startsWith("minecraft:")) return null; // 1.12 RTM ids had no domain -> minecraft:
            key = id.substring(10);
        }
        return TE_KEYS.contains(key) || MCTE_TE_KEYS.contains(key) || (is1710 && K_TE_KEYS.contains(key)) ? key : null;
    }

    /** vanilla 1.7.10 / 1.12 tile entity ids (vanilla BlockEntityIdFix keys and values) */
    static final Set<String> VANILLA_TE_IDS = Set.of(
            "Airportal", "Banner", "Beacon", "Cauldron", "Chest", "Comparator", "Control", "DLDetector", "Dropper",
            "EnchantTable", "EndGateway", "EnderChest", "FlowerPot", "Furnace", "Hopper", "MobSpawner", "Music",
            "Piston", "RecordPlayer", "Sign", "Skull", "Structure", "Trap",
            "minecraft:end_portal", "minecraft:banner", "minecraft:beacon", "minecraft:brewing_stand",
            "minecraft:chest", "minecraft:comparator", "minecraft:command_block", "minecraft:daylight_detector",
            "minecraft:dropper", "minecraft:enchanting_table", "minecraft:end_gateway", "minecraft:ender_chest",
            "minecraft:flower_pot", "minecraft:furnace", "minecraft:hopper", "minecraft:mob_spawner",
            "minecraft:noteblock", "minecraft:piston", "minecraft:jukebox", "minecraft:sign", "minecraft:skull",
            "minecraft:structure_block", "minecraft:dispenser", "minecraft:shulker_box", "minecraft:bed");

    // ------------------------------------------------------------------ entities

    /** 1.7.10 entity name (after the "RTM." mod prefix) -> port entity id; null = placeholder, DROP = removed */
    private static final Map<String, String> K_ENTITIES = new HashMap<>();

    static {
        K_ENTITIES.put("RTM.E.ATC", "rtm:atc");
        K_ENTITIES.put("RTM.E.TrainDetector", "rtm:train_detector");
        K_ENTITIES.put("RTM.E.BumpingPost", "rtm:bumping_post");
        K_ENTITIES.put("RTM.E.Floor", "rtm:floor");
        K_ENTITIES.put("RTM.E.FreightCar", "rtm:freight_car");
        K_ENTITIES.put("RTM.E.Tanker", "rtm:tanker");
        // bogies are not saved in 1.12 / this port: the train spawns them (BogieController#setupBogieOnServer)
        K_ENTITIES.put("RTM.E.Bogie", DROP);
        // ported after the first converter version (wip/entities, 2026-11-11)
        K_ENTITIES.put("RTM.E.Car", "rtm:car");
        K_ENTITIES.put("RTM.E.Ship", "rtm:ship");
        K_ENTITIES.put("RTM.E.Plane", "rtm:plane");
        K_ENTITIES.put("RTM.E.Container", "rtm:container");
        K_ENTITIES.put("RTM.E.Artillery", "rtm:artillery");
        K_ENTITIES.put("RTM.E.Tie", "rtm:tie");
        K_ENTITIES.put("RTM.E.Bullet", "rtm:bullet");
        K_ENTITIES.put("RTM.E.MMBB", "rtm:mmbb");
        K_ENTITIES.put("RTM.E.NPC", "rtm:npc");
        K_ENTITIES.put("RTM.E.Motorman", "rtm:motorman");
        // "RTM.E.Train": chosen from the model's trainType, see LegacyNbt#trainEntityId
    }

    /** 1.7.10 "RTM.RTM.E.ATC" (FML: modid "RTM" + "." + name) or 1.12 "rtm:atc" -> port entity id */
    static String entityId(String id, boolean is1710) {
        if (is1710) {
            String name = id.startsWith("RTM.") ? id.substring(4) : id;
            if (K_ENTITIES.containsKey(name)) return K_ENTITIES.get(name);
            return null;
        }
        if (id.equals("rtm:bogie")) return DROP; // 1.12 RTM did not save bogies either (shouldBeSaved), never seen
        ResourceLocation rl = ResourceLocation.tryParse(id);
        return rl != null && BuiltInRegistries.ENTITY_TYPE.containsKey(rl) ? id : null;
    }

    static boolean isRtmEntity(String id, boolean is1710) {
        return is1710 ? id.startsWith("RTM.") : id.startsWith("rtm:");
    }

    /** 1.7.10 1.7 / 1.12 block name in RTM NBT (ballast, signal base block) -> name the port resolves */
    static String nbtBlockName(String name, boolean is1710) {
        if (name == null || name.isEmpty()) return name;
        if (isRtmName(name)) {
            String n = blockName(name, is1710);
            return n == null || n.equals(DROP) ? "minecraft:air" : n;
        }
        return name; // vanilla 1.7.10 / 1.12 names: resolved through LegacyBlocks by the port
    }
}
