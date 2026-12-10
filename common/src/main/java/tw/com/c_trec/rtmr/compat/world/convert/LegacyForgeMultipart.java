package tw.com.c_trec.rtmr.compat.world.convert;

import dev.architectury.event.events.common.LifecycleEvent;
import dev.architectury.platform.Platform;
import jp.ngt.rtm.RTMCore;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;
import tw.com.c_trec.rtmr.compat.legacy.LegacyBlocks;

import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * ForgeMultipart (1.12.2 2.6.x, {@code forgemultipartcbe}) blocks of converted worlds back to CB Multipart for Forge
 * 1.20.1 (3.3.x, {@code cb_multipart} + {@code cb_microblock}), once that mod is installed; ProjectRed parts in them
 * need the ProjectRed 4.21 module of the part (their part types must be registered).
 * <p>
 * The converter kept every multipart block as an RTM placeholder ({@link LegacyPlaceholderStore}) with its tile entity
 * {@code ccmp:saved_multipart = {parts: [{id: "<part type>", ...part data}]}} (FMP 1.12 names part types with strings;
 * {@code multipart.dat} only holds the scheduler time). This restorer ({@link LegacyRestore#registerBlockRestorer})
 * converts every part and writes CB Multipart's own saved form directly (no compile dependency): block
 * {@code cb_multipart:multipart} + block entity {@code cb_multipart:saved_multipart = {parts: [...]}} (CB's
 * {@code TileNBTContainer}: the same path CB takes for its own blocks when a chunk loads; it builds the real tile on its
 * next tick). Parts:
 * <ul>
 *   <li>microblocks {@code ccmb:mcr_face/hllw/cnr/edge/post} -&gt; {@code cb_microblock:face/hollow/corner/edge/post};
 *   {@code shape} (size &lt;&lt; 4 | slot) is the same in both; the material (1.12 block state string) becomes the 1.20.1
 *   state through the vanilla flattening table and CB's material key ({@code minecraft:stone}, {@code ns:block//prop.value/...}),
 *   which must be a registered CB micro material</li>
 *   <li>vanilla parts {@code minecraft:torch/redtorch/lever/button} ({@code meta}) -&gt; {@code minecraft:torch/redstone_torch/lever/
 *   stone_button/oak_button} ({@code state})</li>
 *   <li>ProjectRed wires, gates and lights ({@link #projectRedPart})</li>
 * </ul>
 * A block with a part that cannot be converted (unknown part type, a material that is not vanilla or not a CB material,
 * a ProjectRed module not installed, IC gates, illumar buttons) stays a placeholder as a whole and keeps its data
 * ({@link LegacyMappings.BlockRestorer#accepts} says no, so it is not retried; the reason is logged once and counted in the
 * conversion record). Item placeholders: microblocks ({@code microblockcbe:microblock}); saws, the stone rod and
 * ProjectRed items are in the json table ({@code projectred_1122.json}). Inert on Fabric (no CB Multipart).
 * <p>
 * 1.7.10 worlds (ForgeMultipart 1.2.0 + ProjectRed 4.7): block {@code ForgeMultipart:block}, tile entity
 * {@code savedMultipart} with the same {@code parts} list; part types without namespace ({@code mcr_*}, {@code mc_*},
 * {@code pr_*}, {@link #convertPart1710}), microblock materials are 1.7.10 block names + {@code _<meta>}
 * ({@link #material1710}); items {@code ForgeMicroblock:microblock} and {@code projectred_1710.json}.
 */
public final class LegacyForgeMultipart {
    public static final String MODID = "cb_multipart";
    static final String MICRO_MODID = "cb_microblock";
    static final ResourceLocation MULTIPART_BLOCK = new ResourceLocation(MODID, "multipart");
    static final String MULTIPART_BLOCK_ENTITY = MODID + ":saved_multipart";
    static final String OLD_TILE = "ccmp:saved_multipart";
    /** ForgeMultipart 1.2.0 (1.7.10): block {@code ForgeMultipart:block}, tile entity {@code savedMultipart} */
    static final String OLD_TILE_1710 = "savedMultipart";
    static final List<String> OLD_BLOCKS = List.of("forgemultipartcbe:multipart_block", "ForgeMultipart:block");
    static final String RESTORED_REASON = "cb_multipart v1";
    static final String MICROBLOCK_ITEM = "microblockcbe:microblock";
    static final String MICROBLOCK_ITEM_1710 = "forgemicroblock:microblock";
    static final String SOURCE_1710 = "1.7.10";

    /** old microblock part type -&gt; CB Multipart 1.20.1 part type */
    private static final Map<String, String> MICROBLOCKS = Map.of(
            "ccmb:mcr_face", MICRO_MODID + ":face", "ccmb:mcr_hllw", MICRO_MODID + ":hollow",
            "ccmb:mcr_cnr", MICRO_MODID + ":corner", "ccmb:mcr_edge", MICRO_MODID + ":edge",
            "ccmb:mcr_post", MICRO_MODID + ":post");
    /** 1.7.10 microblock part types (no namespace) */
    private static final Map<String, String> MICROBLOCKS_1710 = Map.of(
            "mcr_face", MICRO_MODID + ":face", "mcr_hllw", MICRO_MODID + ":hollow",
            "mcr_cnr", MICRO_MODID + ":corner", "mcr_edge", MICRO_MODID + ":edge",
            "mcr_post", MICRO_MODID + ":post");
    /** 1.12 EnumDyeColor.toString() (FMP's material keys use it) -&gt; property name */
    private static final Map<String, String> VALUE_ALIASES = Map.of("lightBlue", "light_blue", "lines", "lines_y");
    static final String[] COLOURS = {"white", "orange", "magenta", "light_blue", "yellow", "lime", "pink", "gray",
            "light_gray", "cyan", "purple", "blue", "brown", "green", "red", "black"};

    private static final Set<String> WARNED = ConcurrentHashMap.newKeySet();
    /** positions whose block could not be converted this session (counted once) */
    private static final Set<String> COUNTED = ConcurrentHashMap.newKeySet();
    private static volatile MinecraftServer server;
    static long restored;

    private LegacyForgeMultipart() {
    }

    /** registers the restorers when CB Multipart is installed (LegacyWorldConversion.init) */
    static void init() {
        if (!Platform.isModLoaded(MODID)) return;
        LegacyRestore.registerBlockRestorer(OLD_BLOCKS, new LegacyMappings.BlockRestorer() {
            @Override
            public boolean restore(ServerLevel level, LegacyPlaceholderStore.Entry entry) {
                return restoreBlock(level, entry);
            }

            @Override
            public boolean accepts(LegacyPlaceholderStore.Entry entry) {
                return convertBlock(entry.tileEntity(), entry.source(), null) != null;
            }
        });
        LegacyRestore.registerItemRestorer(LegacyForgeMultipart::restoreItem);
        LifecycleEvent.SERVER_BEFORE_START.register(s -> server = s);
        LifecycleEvent.SERVER_STOPPED.register(s -> {
            server = null;
            COUNTED.clear();
        });
        RTMCore.LOGGER.info("[RTM legacy] CB Multipart found: old ForgeMultipart / ProjectRed multipart blocks of converted worlds are restored");
    }

    // ================================================================== blocks

    static boolean restoreBlock(ServerLevel level, LegacyPlaceholderStore.Entry e) {
        if (!BuiltInRegistries.BLOCK.containsKey(MULTIPART_BLOCK)) return false;
        StringBuilder why = new StringBuilder();
        ListTag parts = convertBlock(e.tileEntity(), e.source(), why);
        if (parts == null) {
            unsupported(level, e.pos(), why.toString());
            return false;
        }
        BlockPos pos = e.pos();
        BlockState state = BuiltInRegistries.BLOCK.get(MULTIPART_BLOCK).defaultBlockState();
        CompoundTag nbt = new CompoundTag();
        nbt.putString("id", MULTIPART_BLOCK_ENTITY);
        nbt.putInt("x", pos.getX());
        nbt.putInt("y", pos.getY());
        nbt.putInt("z", pos.getZ());
        nbt.put("parts", parts);
        BlockEntity be = BlockEntity.loadStatic(pos, state, nbt);
        if (be == null) {
            if (WARNED.add("be")) RTMCore.LOGGER.warn("[RTM legacy] CB Multipart block entity for {} could not be made", pos);
            return false;
        }
        // archived with this restorer's reason first; the placeholder's onRemove then finds nothing left to archive
        LegacyPlaceholderStore.markRestored(level, pos, RESTORED_REASON);
        level.removeBlockEntity(pos);
        level.setBlock(pos, state, Block.UPDATE_CLIENTS);
        // CB's own chunk-load form: the saved container turns into the real multipart tile on its next tick
        level.setBlockEntity(be);
        restored++;
        return true;
    }

    /** a block that stays a placeholder: logged once per reason, counted once per position and session */
    private static void unsupported(ServerLevel level, BlockPos pos, String why) {
        if (!COUNTED.add(level.dimension().location() + " " + pos.asLong())) return;
        LegacyWorld w = world(level.getServer());
        if (w != null) w.stats.inc("multipart blocks kept as placeholders: " + why);
        if (WARNED.add("why " + why)) {
            RTMCore.LOGGER.warn("[RTM legacy] multipart block at {} stays a placeholder (original data kept): {} (logged once per reason)", pos, why);
        }
    }

    /**
     * the CB Multipart 1.20.1 part list of an old {@code ccmp:saved_multipart} (1.12.2) or {@code savedMultipart} (1.7.10)
     * tile entity, or null when it is not one or a part cannot be converted ({@code why}, when given, gets the reason)
     */
    static ListTag convertBlock(CompoundTag te, String source, StringBuilder why) {
        String tile = te == null ? "" : te.getString("id");
        boolean is1710 = OLD_TILE_1710.equals(tile);
        if (!is1710 && !OLD_TILE.equals(tile) || !te.contains("parts", Tag.TAG_LIST)) {
            if (why != null) why.append("no ForgeMultipart tile entity");
            return null;
        }
        String expected = is1710 ? SOURCE_1710 : "1.12.2";
        if (source != null && !source.isEmpty() && !expected.equals(source)) {
            if (why != null) why.append("a ").append(tile).append(" tile entity in a ").append(source).append(" block");
            return null;
        }
        ListTag old = te.getList("parts", Tag.TAG_COMPOUND);
        if (old.isEmpty()) {
            if (why != null) why.append("no parts");
            return null;
        }
        ListTag out = new ListTag();
        for (int i = 0; i < old.size(); i++) {
            CompoundTag p = is1710 ? convertPart1710(old.getCompound(i), why) : convertPart(old.getCompound(i), why);
            if (p == null) return null;
            out.add(p);
        }
        return out;
    }

    /** one 1.12.2 part: the 1.20.1 part tag ({@code id} + data), or null ({@code why} gets the reason) */
    static CompoundTag convertPart(CompoundTag p, StringBuilder why) {
        String id = p.getString("id").toLowerCase(Locale.ROOT);
        CompoundTag out;
        try {
            String micro = MICROBLOCKS.get(id);
            if (micro != null) out = microblock(p, micro, material(p.getString("material")), why);
            else if (id.startsWith("minecraft:")) out = vanillaPart(p, id, why);
            else if (id.startsWith("projectred-")) out = projectRedPart(p, id, why);
            else out = fail(why, "part " + id);
        } catch (RuntimeException ex) {
            out = fail(why, "unreadable part " + id + " (" + ex + ")");
        }
        return installed(out, why);
    }

    /**
     * one 1.7.10 part (ForgeMultipart 1.2.0 / ProjectRed 4.7): the 1.20.1 part tag, or null ({@code why} gets the reason).
     * The part data is the one 1.12 kept (same keys and meanings) apart from the part type names, the microblock
     * material names ({@link #material1710}), the vanilla parts' {@code meta} and the lights' fields.
     */
    static CompoundTag convertPart1710(CompoundTag p, StringBuilder why) {
        String id = p.getString("id");
        CompoundTag out;
        try {
            String micro = MICROBLOCKS_1710.get(id);
            if (micro != null) out = microblock(p, micro, material1710(p.getString("material")), why);
            else if (id.startsWith("mc_")) out = vanillaPart1710(p, id, why);
            else if (id.startsWith("pr_")) out = projectRedPart1710(p, id, why);
            else out = fail(why, "part " + id);
        } catch (RuntimeException ex) {
            out = fail(why, "unreadable part " + id + " (" + ex + ")");
        }
        return installed(out, why);
    }

    /** {@code out} when its part type is registered (the mod of the part is installed), else null */
    private static CompoundTag installed(CompoundTag out, StringBuilder why) {
        if (out == null) return null;
        ResourceLocation type = ResourceLocation.tryParse(out.getString("id"));
        if (type == null || !registered(PART_TYPES, type)) return fail(why, "part type " + out.getString("id") + " not installed");
        return out;
    }

    static CompoundTag fail(StringBuilder why, String reason) {
        if (why != null) why.append(reason);
        return null;
    }

    private static CompoundTag microblock(CompoundTag p, String type, String mat, StringBuilder why) {
        if (mat == null) return fail(why, "microblock material " + p.getString("material"));
        CompoundTag out = new CompoundTag();
        out.putString("id", type);
        out.putByte("shape", p.getByte("shape"));
        out.putString("material", mat);
        return out;
    }

    /** FMP's minecraft parts ({@code meta} = the 1.12 block's metadata, 0x80 = the other block) -&gt; CB's state parts */
    private static CompoundTag vanillaPart(CompoundTag p, String id, StringBuilder why) {
        int meta = p.getByte("meta") & 255;
        int block;
        String type;
        switch (id) {
            case "minecraft:torch" -> {
                block = 50;
                type = "minecraft:torch";
            }
            case "minecraft:redtorch" -> {
                block = (meta & 128) != 0 ? 76 : 75;
                type = "minecraft:redstone_torch";
            }
            case "minecraft:lever" -> {
                block = 69;
                type = "minecraft:lever";
            }
            case "minecraft:button" -> {
                block = (meta & 128) != 0 ? 143 : 77;
                type = block == 143 ? "minecraft:oak_button" : "minecraft:stone_button";
            }
            default -> {
                return fail(why, "part " + id);
            }
        }
        return statePart(type, block, meta & 127, id, why);
    }

    /**
     * ForgeMultipart 1.7.10's minecraft parts {@code mc_torch / mc_redtorch / mc_lever / mc_button}: {@code meta} is the
     * vanilla metadata plus 16 = lit redstone torch / wooden button. A pressed button comes back released (its release
     * tick is not carried over; 1.7.10 released it on the scheduled tick after loading).
     */
    private static CompoundTag vanillaPart1710(CompoundTag p, String id, StringBuilder why) {
        int meta = p.getByte("meta") & 255;
        return switch (id) {
            case "mc_torch" -> statePart("minecraft:torch", 50, meta & 7, id, why);
            case "mc_redtorch" -> statePart("minecraft:redstone_torch", (meta & 16) != 0 ? 76 : 75, meta & 7, id, why);
            case "mc_lever" -> statePart("minecraft:lever", 69, meta & 15, id, why);
            case "mc_button" -> (meta & 16) != 0
                    ? statePart("minecraft:oak_button", 143, meta & 7, id, why)
                    : statePart("minecraft:stone_button", 77, meta & 7, id, why);
            default -> fail(why, "part " + id);
        };
    }

    /** CB's state part {@code type} with the 1.20.1 state of legacy block id / meta */
    private static CompoundTag statePart(String type, int block, int meta, String id, StringBuilder why) {
        BlockState s = LegacyBlocks.toState(block, meta);
        if (s.isAir()) return fail(why, "part " + id + " meta " + meta);
        CompoundTag out = new CompoundTag();
        out.putString("id", type);
        out.put("state", NbtUtils.writeBlockState(s));
        return out;
    }

    // ================================================================== ProjectRed parts

    /** ProjectRed 4.9 (1.12.2) gate subIDs -&gt; ProjectRed 4.21 gate part / item names (same order, IC gate 34 has none) */
    static final String[] GATES = {"or_gate", "nor_gate", "not_gate", "and_gate", "nand_gate", "xor_gate", "xnor_gate",
            "buffer_gate", "multiplexer_gate", "pulse_gate", "repeater_gate", "randomizer_gate", "sr_latch_gate",
            "toggle_latch_gate", "transparent_latch_gate", "light_sensor_gate", "rain_sensor_gate", "timer_gate",
            "sequencer_gate", "counter_gate", "state_cell_gate", "synchronizer_gate", "bus_transceiver_gate",
            "null_cell_gate", "invert_cell_gate", "buffer_cell_gate", "comparator_gate", "and_cell_gate",
            "bus_randomizer_gate", "bus_converter_gate", "bus_input_panel_gate", "stacking_latch_gate",
            "segment_display_gate", "dec_randomizer_gate"};
    private static final Set<String> GATE_TYPES = Set.of("projectred-integration:simple_gate", "projectred-integration:complex_gate",
            "projectred-integration:array_gate", "projectred-integration:bundled_gate", "projectred-integration:neighbor_gate");
    /** old light part types -&gt; 4.21 light names ({@code <colour>[_inverted]_<name>}) */
    private static final Map<String, String> LIGHTS = Map.of("projectred-illumination:lantern", "lantern",
            "projectred-illumination:fixture_light", "fixture_light", "projectred-illumination:cage_lamp", "cage_light",
            "projectred-illumination:fallout_lamp", "fallout_light");

    /**
     * ProjectRed 4.9 parts -&gt; ProjectRed 4.21 (its part data is a port of the 1.12 one: same keys and meanings, the
     * 4.21 code also reads the few old forms it changed, e.g. bus converter / segment display / power wires):
     * <ul>
     *   <li>wires {@code projectred-transmission:wireredalloy / wireinsulated / wirebundled / framedwire* / low_power /
     *   framed_low_power}: one part type per colour now ({@code <colour>_insulated_wire}, {@code neutral|<colour>_bundled_wire},
     *   ...), {@code colour} is dropped, the framed wires' microblock jacket ({@code hasmat} / {@code mat}) gets the CB material key</li>
     *   <li>gates {@code projectred-integration:*_gate} ({@code subID}): one part type per gate ({@link #GATES}), {@code subID} dropped</li>
     *   <li>lights {@code projectred-illumination:lantern / fixture_light / cage_lamp / fallout_lamp}: {@code sh} = colour |
     *   side &lt;&lt; 4 | inverted 0x80 -&gt; part type {@code <colour>[_inverted]_<light>} + {@code side}, {@code pow}</li>
     * </ul>
     * IC gates (fabrication) and illumar buttons have no 4.21 part.
     */
    static CompoundTag projectRedPart(CompoundTag p, String id, StringBuilder why) {
        if (GATE_TYPES.contains(id)) {
            int sub = p.getByte("subID");
            if (sub < 0 || sub >= GATES.length) return fail(why, "gate " + id + " subID " + sub);
            CompoundTag out = copyExcept(p, "id", "subID");
            out.putString("id", "projectred_integration:" + GATES[sub]);
            return out;
        }
        String light = LIGHTS.get(id);
        if (light != null) {
            int sh = p.getByte("sh");
            CompoundTag out = new CompoundTag();
            out.putString("id", "projectred_illumination:" + COLOURS[sh & 15] + ((sh & 128) != 0 ? "_inverted" : "") + "_" + light);
            out.putBoolean("pow", p.getBoolean("pow"));
            out.putByte("side", (byte) (sh >> 4 & 7));
            return out;
        }
        String wire = switch (id) {
            case "projectred-transmission:wireredalloy" -> "red_alloy_wire";
            case "projectred-transmission:wireinsulated" -> colour(p, false) + "_insulated_wire";
            case "projectred-transmission:wirebundled" -> colour(p, true) + "_bundled_wire";
            case "projectred-transmission:framedwireredalloy" -> "framed_red_alloy_wire";
            case "projectred-transmission:framedwireinsulated" -> colour(p, false) + "_framed_insulated_wire";
            case "projectred-transmission:framedwirebundled" -> colour(p, true) + "_framed_bundled_wire";
            case "projectred-transmission:low_power" -> "low_load_power_wire";
            case "projectred-transmission:framed_low_power" -> "low_load_framed_power_wire";
            default -> null;
        };
        if (wire == null) return fail(why, "part " + id);
        return wirePart(p, id, wire, false, why);
    }

    /** a wire part: {@code colour} is in the part type now, the framed wires' jacket material becomes the CB key */
    private static CompoundTag wirePart(CompoundTag p, String id, String wire, boolean is1710, StringBuilder why) {
        if (wire.startsWith("null_")) return fail(why, "wire " + id + " colour " + p.getByte("colour"));
        CompoundTag out = copyExcept(p, "id", "colour", "hasmat", "mat", "nolegacy");
        out.putString("id", "projectred_transmission:" + wire);
        // 1.7.10 FramedWirePart.load: a jacket whose material is gone (pre-"nolegacy" saves) counts as none
        if (p.getBoolean("hasmat") && !(is1710 && p.getString("mat").isEmpty())) {
            String mat = is1710 ? material1710(p.getString("mat")) : material(p.getString("mat"));
            if (mat == null) return fail(why, "framed wire jacket material " + p.getString("mat"));
            out.putString("mat", mat);
        }
        return out;
    }

    /** ProjectRed 4.7 (1.7.10) gate part types; {@code subID} is the same gate list as 1.12 ({@link #GATES}) */
    private static final Set<String> GATE_TYPES_1710 = Set.of("pr_sgate", "pr_igate", "pr_agate", "pr_bgate", "pr_tgate", "pr_rgate");
    /** 1.7.10 light part types -&gt; 4.21 light names ({@code pr_cagelamp} is the fallout light, {@code pr_cagelamp2} the cage lamp) */
    private static final Map<String, String> LIGHTS_1710 = Map.of("pr_lantern", "lantern", "pr_fixture", "fixture_light",
            "pr_cagelamp", "fallout_light", "pr_cagelamp2", "cage_light");

    /**
     * ProjectRed 4.7 (1.7.10) parts -&gt; ProjectRed 4.21. The 1.7.10 part data is the 1.12 one (the 1.12 code is a
     * port of it) apart from:
     * <ul>
     *   <li>part type names: gates {@code pr_sgate / igate / agate / bgate / tgate / rgate} ({@code subID} in the same
     *   gate list), wires {@code pr_redwire / insulated / bundled / pwrlow} and framed {@code pr_fredwire / finsulated /
     *   fbundled / fpwrlow}, lights {@code pr_lantern / fixture / cagelamp (fallout) / cagelamp2 (cage)}</li>
     *   <li>{@code nolegacy}: gates and framed wires saved before it kept {@code connMap} as a short (1.7.10 GatePart.load
     *   adds 0xF000) / a jacket without material; dropped after reading</li>
     *   <li>lights keep {@code meta} (colour), {@code inv}, {@code side}, {@code pow} instead of the packed {@code sh}</li>
     * </ul>
     * IC gates ({@code pr_icgate}) and illumar buttons have no 4.21 part.
     */
    static CompoundTag projectRedPart1710(CompoundTag p, String id, StringBuilder why) {
        if (GATE_TYPES_1710.contains(id)) {
            int sub = p.getByte("subID");
            if (sub < 0 || sub >= GATES.length) return fail(why, "gate " + id + " subID " + sub);
            CompoundTag out = copyExcept(p, "id", "subID", "nolegacy");
            if (!p.getBoolean("nolegacy")) out.putInt("connMap", p.getShort("connMap") | 0xF000);
            out.putString("id", "projectred_integration:" + GATES[sub]);
            return out;
        }
        String light = LIGHTS_1710.get(id);
        if (light != null) {
            CompoundTag out = new CompoundTag();
            out.putString("id", "projectred_illumination:" + COLOURS[p.getByte("meta") & 15]
                    + (p.getBoolean("inv") ? "_inverted" : "") + "_" + light);
            out.putBoolean("pow", p.getBoolean("pow"));
            out.putByte("side", (byte) (p.getByte("side") & 7));
            return out;
        }
        String wire = switch (id) {
            case "pr_redwire" -> "red_alloy_wire";
            case "pr_insulated" -> colour(p, false) + "_insulated_wire";
            case "pr_bundled" -> colour(p, true) + "_bundled_wire";
            case "pr_fredwire" -> "framed_red_alloy_wire";
            case "pr_finsulated" -> colour(p, false) + "_framed_insulated_wire";
            case "pr_fbundled" -> colour(p, true) + "_framed_bundled_wire";
            case "pr_pwrlow" -> "low_load_power_wire";
            case "pr_fpwrlow" -> "low_load_framed_power_wire";
            default -> null;
        };
        if (wire == null) return fail(why, "pr_icgate".equals(id) ? "IC gate (no ProjectRed 4.21 part)" : "part " + id);
        return wirePart(p, id, wire, true, why);
    }

    /** a wire's colour name ("null" when out of range); bundled -1 = neutral */
    private static String colour(CompoundTag p, boolean bundled) {
        int c = p.getByte("colour");
        if (bundled && c == -1) return "neutral";
        return c >= 0 && c < 16 ? COLOURS[c] : "null";
    }

    private static CompoundTag copyExcept(CompoundTag p, String... keys) {
        CompoundTag out = p.copy();
        for (String k : keys) out.remove(k);
        return out;
    }

    // ================================================================== microblock materials

    private static final Map<String, String> MATERIALS = new ConcurrentHashMap<>();

    /**
     * an old FMP material name ({@code minecraft:stone[variant=smooth_andesite]}, {@code minecraft:iron_block}, ProjectRed
     * {@code projectred-illumination:lamp[colour:5]}) -&gt; the registered CB 1.20.1 material key, or null
     */
    static String material(String old) {
        if (old == null || old.isEmpty()) return null;
        String cached = MATERIALS.get(old);
        if (cached != null) return cached.isEmpty() ? null : cached;
        String key = null;
        try {
            BlockState s = materialState(old);
            if (s != null && !s.isAir()) {
                ResourceLocation rl = materialKey(s);
                if (registered(MICRO_MATERIALS, rl)) key = rl.toString();
            }
        } catch (RuntimeException ex) {
            if (WARNED.add("mat " + old)) RTMCore.LOGGER.warn("[RTM legacy] microblock material {}: {}", old, ex.toString());
        }
        MATERIALS.put(old, key == null ? "" : key);
        return key;
    }

    private static BlockState materialState(String old) {
        String lamp = "projectred-illumination:lamp[colour:";
        if (old.startsWith(lamp) && old.endsWith("]")) {
            // ProjectRed illumar lamp materials: 4.21 registers the inverted (always lit) lamp blocks as materials
            int c = Integer.parseInt(old.substring(lamp.length(), old.length() - 1));
            ResourceLocation b = new ResourceLocation("projectred_illumination", COLOURS[c & 15] + "_inverted_illumar_lamp");
            return BuiltInRegistries.BLOCK.containsKey(b) ? BuiltInRegistries.BLOCK.get(b).defaultBlockState() : null;
        }
        int br = old.indexOf('[');
        String name = (br < 0 ? old : old.substring(0, br)).toLowerCase(Locale.ROOT);
        if (!name.startsWith("minecraft:")) return null; // other mods' blocks: their meta is unknown here
        Map<String, String> props = new HashMap<>();
        if (br >= 0 && old.endsWith("]")) {
            for (String kv : old.substring(br + 1, old.length() - 1).split(",")) {
                int eq = kv.indexOf('=');
                if (eq <= 0) continue;
                String v = kv.substring(eq + 1);
                props.put(kv.substring(0, eq), VALUE_ALIASES.getOrDefault(v, v));
            }
        }
        return LegacyChiselsAndBits.vanillaByProperties(name, props);
    }

    /**
     * a ForgeMultipart 1.7.10 material name ({@code BlockMicroMaterial.materialKey}: the 1.7.10 block registry name, plus
     * {@code _<meta>} when the metadata is not 0, e.g. {@code minecraft:wool_9}, {@code uptodate:concrete_7},
     * {@code ProjRed|Exploration:projectred.exploration.stone_11}) -&gt; the registered CB 1.20.1 material key, or null.
     * Vanilla blocks go through the flattening table, other mods through the converter's mod content table
     * ({@link LegacyModContent}) and the 1.7.10 json mappings.
     */
    static String material1710(String old) {
        if (old == null || old.isEmpty()) return null;
        String ck = SOURCE_1710 + " " + old;
        String cached = MATERIALS.get(ck);
        if (cached != null) return cached.isEmpty() ? null : cached;
        String key = null;
        try {
            BlockState s = legacyState1710(old, 0);
            int u = old.lastIndexOf('_');
            if (s == null && u > old.indexOf(':') && u < old.length() - 1 && old.substring(u + 1).chars().allMatch(Character::isDigit)) {
                s = legacyState1710(old.substring(0, u), Integer.parseInt(old.substring(u + 1)));
            }
            if (s != null && !s.isAir()) {
                ResourceLocation rl = materialKey(s);
                if (registered(MICRO_MATERIALS, rl)) key = rl.toString();
            }
        } catch (RuntimeException ex) {
            if (WARNED.add("mat " + ck)) RTMCore.LOGGER.warn("[RTM legacy] 1.7.10 microblock material {}: {}", old, ex.toString());
        }
        MATERIALS.put(ck, key == null ? "" : key);
        return key;
    }

    /** the 1.20.1 state of a 1.7.10 block name + metadata, or null when it is unknown / not mapped */
    private static BlockState legacyState1710(String name, int meta) {
        if (name.startsWith("minecraft:")) {
            LegacyBlocks.LegacyBlock b = LegacyBlocks.byName(name);
            if (b == null || meta < 0 || meta > 15) return null;
            BlockState s = b.getState(meta);
            return s.isAir() ? null : s;
        }
        BlockState s = LegacyModContent.blockState(name, meta);
        return s != null ? s : LegacyMappings.mappedState(name, meta, SOURCE_1710);
    }

    /** CB's {@code BlockMicroMaterial.makeMaterialKey}: {@code ns:path} or {@code ns:path//prop.value/prop.value} */
    static ResourceLocation materialKey(BlockState state) {
        ResourceLocation id = BuiltInRegistries.BLOCK.getKey(state.getBlock());
        StringBuilder path = new StringBuilder(id.getPath());
        if (!state.getProperties().isEmpty()) {
            path.append("//");
            for (Map.Entry<Property<?>, Comparable<?>> e : state.getValues().entrySet()) {
                if (path.charAt(path.length() - 2) != '/') path.append('/');
                path.append(e.getKey().getName()).append('.').append(valueName(e.getKey(), e.getValue()));
            }
        }
        return new ResourceLocation(id.getNamespace(), path.toString());
    }

    @SuppressWarnings("unchecked")
    private static <T extends Comparable<T>> String valueName(Property<T> p, Comparable<?> v) {
        return p.getName((T) v);
    }

    // ================================================================== CB registries (reflection: no compile dependency)

    static final String[] PART_TYPES = {"codechicken.multipart.init.MultiPartRegistries", "MULTIPART_TYPES"};
    static final String[] MICRO_MATERIALS = {"codechicken.microblock.util.MicroMaterialRegistry", "MICRO_MATERIALS"};
    private static final Map<String, Object[]> REGISTRIES = new ConcurrentHashMap<>();

    /** is {@code rl} in the CB Forge registry held by the static field {@code reg = {class, field}}? */
    static boolean registered(String[] reg, ResourceLocation rl) {
        Object[] r = REGISTRIES.computeIfAbsent(reg[0], k -> {
            try {
                Object registry = Class.forName(reg[0]).getField(reg[1]).get(null);
                Method m = registry.getClass().getMethod("containsKey", ResourceLocation.class);
                m.setAccessible(true);
                return new Object[]{registry, m};
            } catch (ReflectiveOperationException | RuntimeException | LinkageError ex) {
                RTMCore.LOGGER.warn("[RTM legacy] CB registry {}.{} not readable: {}", reg[0], reg[1], ex.toString());
                return new Object[0];
            }
        });
        if (r.length == 0) return false;
        try {
            return (Boolean) ((Method) r[1]).invoke(r[0], rl);
        } catch (ReflectiveOperationException | RuntimeException ex) {
            if (WARNED.add("reg " + reg[0])) RTMCore.LOGGER.warn("[RTM legacy] CB registry {} lookup failed: {}", reg[0], ex.toString());
            return false;
        }
    }

    // ================================================================== items

    /**
     * placeholder microblock items: {@code microblockcbe:microblock} (1.12) / {@code ForgeMicroblock:microblock} (1.7.10)
     * (meta = factory &lt;&lt; 8 | size, tag.mat) -&gt; {@code cb_microblock:microblock}
     */
    static ItemStack restoreItem(ItemStack stack) {
        CompoundTag legacy = stack.getTag() != null ? stack.getTag().getCompound(LegacyConverter.PLACEHOLDER_KEY) : null;
        String name = legacy == null ? "" : legacy.getString(LegacyConverter.PLACEHOLDER_KEY_NAME).toLowerCase(Locale.ROOT);
        boolean is1710 = MICROBLOCK_ITEM_1710.equals(name);
        if (!is1710 && !MICROBLOCK_ITEM.equals(name)) return null;
        ResourceLocation item = new ResourceLocation(MICRO_MODID, "microblock");
        if (!BuiltInRegistries.ITEM.containsKey(item)) return null;
        int meta = legacy.getInt("Meta");
        int factory = meta >> 8, size = meta & 255;
        CompoundTag tag = legacy.getCompound("Tag");
        String mat = is1710 ? material1710(tag.getString("mat")) : material(tag.getString("mat"));
        if (factory < 0 || factory > 3 || (size != 1 && size != 2 && size != 4) || mat == null) return null;
        ItemStack r = new ItemStack(BuiltInRegistries.ITEM.get(item), stack.getCount());
        CompoundTag t = new CompoundTag();
        t.putInt("factory_id", factory);
        t.putInt("size", size);
        t.putString("mat", mat);
        r.setTag(t);
        MinecraftServer s = server;
        if (s != null) LegacyMappings.archive(s.overworld(), "item x" + stack.getCount(), legacy, item.toString());
        return r;
    }

    private static LegacyWorld world(MinecraftServer s) {
        if (s == null) return null;
        LegacyWorld w = LegacyWorld.forRoot(LegacyWorldConversion.root(s));
        return w.isLegacy() ? w : null;
    }
}
