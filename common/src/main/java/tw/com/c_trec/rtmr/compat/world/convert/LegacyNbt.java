package tw.com.c_trec.rtmr.compat.world.convert;

import com.mojang.serialization.Dynamic;
import jp.ngt.rtm.RTMCore;
import jp.ngt.rtm.RTMResource;
import jp.ngt.rtm.entity.train.util.TrainState;
import jp.ngt.rtm.modelpack.ModelPackManager;
import jp.ngt.rtm.modelpack.modelset.ResourceSet;
import jp.ngt.rtm.modelpack.cfg.RRSConfig;
import jp.ngt.rtm.modelpack.cfg.SignboardConfig;
import jp.ngt.rtm.modelpack.cfg.TrainConfig;
import jp.ngt.rtm.modelpack.state.DataEntry;
import jp.ngt.rtm.modelpack.state.ResourceState;
import net.minecraft.SharedConstants;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.NumericTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.datafix.DataFixers;
import net.minecraft.util.datafix.fixes.References;

import java.util.Base64;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * NBT of old RTM tile entities, entities and item stacks -> what this port reads (the 1.12.2 AppleExtended format).
 * 1.12.2 data already has that format: only ids and item stacks change. 1.7.10 KaizPatchX data gets the rules of
 * docs/world-conversion.md (model names into the ResourceState, rail Property -> State, TrainState bytes -> DataMap,
 * placement keys, KaizPatchX DataMap namespaces, the legacy defaults KaizPatchX applied when it loaded the data).
 * Chunks KaizPatchX never saved again keep the format of the original RTM even when the world was last opened with
 * KaizPatchX, so that format is recognized by the data itself ({@link LegacyOriginalRtm}).
 */
final class LegacyNbt {
    private LegacyNbt() {
    }

    static final int WHITE = ResourceState.NO_COLOR;

    // ================================================================== item stacks

    /** result of an RTM item: id, metadata and tag in the 1.12 / port format; null id = placeholder */
    record RtmItem(String id, int meta, CompoundTag tag) {
    }

    /** 1.7.10 K item path -> 1.12 path; {path, meta} for items that became installed objects in 1.12 */
    private static final Map<String, String> K_ITEMS = new HashMap<>();
    private static final Map<String, Integer> K_ITEM_TO_INSTALLED = Map.of(
            "itemRailroadSign", 6, "itemSignal", 7, "itemLinePole", 14, "itemPipe", 4);

    static {
        String[][] t = {
                {"bogie", "bogie"}, {"installedObject", "installed_object"}, {"material", "material"},
                {"crowbar", "crowbar"}, {"itemTrain", "item_train"}, {"itemMotorman", "item_motorman"},
                {"itemCargo", "item_cargo"}, {"ticket", "ticket"}, {"ticketBook", "ticketbook"}, {"icCard", "ic_card"},
                {"itemLargeRail", "item_large_rail"}, {"money", "money"}, {"wrench", "wrench"},
                {"itemMirror", "item_mirror"}, {"itemVehicle", "item_vehicle"}, {"itemWire", "item_wire"},
                {"handgun", "handgun"}, {"rifle", "rifle"}, {"autoloading_rifle", "autoloading_rifle"},
                {"sniper_rifle", "sniper_rifle"}, {"smg", "smg"}, {"amr", "amr"},
                {"magazine_handgun", "magazine_handgun"}, {"magazine_rifle", "magazine_rifle"},
                {"magazine_alr", "magazine_alr"}, {"magazine_sr", "magazine_sr"}, {"magazine_smg", "magazine_smg"},
                {"magazine_amr", "magazine_amr"}, {"bullet", "bullet"}, {"nvd", "nvd"},
                {"bucketLiquid", "bucket_liquid"}, {"ironHacksaw", "iron_hacksaw"}, {"ingotSteel", "ingot_steel"},
                {"paddle", "paddle"}, {"coke", "coke"}, {"bellows", "bellows"}, {"paint_tool", "paint_tool"},
                {"camera", "camera"},
        };
        for (String[] s : t) K_ITEMS.put(s[0], s[1]);
    }

    /**
     * An RTM item of an old world -> port item. {@code tag} is the old stack tag (may be null, is not modified).
     */
    static RtmItem rtmItem(String legacyName, int damage, CompoundTag tag, LegacyWorld w) {
        CompoundTag t = tag == null ? new CompoundTag() : tag.copy();
        boolean k = w.is1710();
        String path = LegacyIds.path(legacyName);
        if (LegacyIds.isMcteName(legacyName)) {
            // MCTE: same item names and stack data (miniature BlocksData / Scale) in 1.7.10, 1.12 and the port;
            // a 1.7.10 MiniatureStorageExtended reference gets its stored block data back inline
            ResourceLocation m = new ResourceLocation(LegacyIds.MCTE_NS, path);
            if (k) LegacyMiniatureStore.inline(t, w);
            return BuiltInRegistries.ITEM.containsKey(m) ? new RtmItem(m.toString(), damage, t) : null;
        }
        String target;
        int meta = damage;
        if (k) {
            if (K_ITEM_TO_INSTALLED.containsKey(path)) {
                target = "installed_object";
                meta = K_ITEM_TO_INSTALLED.get(path);
                String model = t.getString("ModelName");
                if (model.isEmpty()) {
                    model = switch (path) {
                        case "itemRailroadSign" -> "textures/rrs/rrs_01.png";
                        case "itemSignal" -> "4colorB";
                        case "itemLinePole" -> poleModel(damage);
                        default -> w.hasOriginalItems() ? LegacyOriginalRtm.pipeModel(damage) : LegacyOriginalRtm.BENT_PIPE;
                    };
                }
                t.putString("ModelName", model);
            } else if (K_ITEMS.containsKey(path)) {
                target = K_ITEMS.get(path);
                switch (path) {
                    case "installedObject":
                        String lamp = LegacyOriginalRtm.lampModel(damage, w);
                        if (lamp != null) {
                            meta = 0;
                            t.putString("ModelName", lamp);
                            break;
                        }
                        // K 24 = Transponder (1.12 24 = Mechanism); 2/6/7/15 were not placeable in K
                        if (damage == 24 || damage == 2 || damage == 6 || damage == 7 || damage == 15) return null;
                        break;
                    case "itemTrain":
                        if (damage == 1 && t.getString("ModelName").isEmpty()) t.putString("ModelName", "223h");
                        break;
                    case "itemMotorman":
                        if (damage == 1 && t.getString("ModelName").isEmpty()) t.putString("ModelName", "AttendantNGT01");
                        break;
                    case "wrench":
                        meta = 0; // 1.12 wrench has no modes
                        t.remove("ModeLocked");
                        break;
                    case "bucketLiquid":
                        return bucket(damage, t, w);
                    default:
                        break;
                }
            } else {
                // block items
                String block = LegacyIds.blockName(legacyName, true);
                if (block == null || block.equals(LegacyIds.DROP)) return null;
                target = block.substring(4);
                if (target.equals("marker") || target.equals("marker_switch")) {
                    // K marker item meta 0 picks one of 8 directions = fixRTM merged marker (meta 8)
                    meta = damage == 0 ? 8 : damage;
                } else if (!target.equals("signal_converter") && !target.equals("train_workbench")) {
                    meta = 0;
                }
            }
            kItemTag(t);
        } else {
            target = path;
        }
        ResourceLocation rl = new ResourceLocation(RTMCore.MODID, target);
        if (!BuiltInRegistries.ITEM.containsKey(rl)) return null;
        // item flattening (docs/ItemFlattening.md): a kind by meta -> its own id, no meta; a meta that did nothing in the
        // port -> placeholder (null); counters (tickets, magazines, guns, bucket) keep their Damage
        String flat = tw.com.c_trec.rtmr.item.flattening.ItemFlattening.lookup(rl.toString(), meta);
        if (flat != null) {
            return flat.equals(tw.com.c_trec.rtmr.item.flattening.ItemFlattening.PLACEHOLDER_ID) ? null : new RtmItem(flat, 0, t);
        }
        return new RtmItem(rl.toString(), meta, t);
    }

    /** K item tag: ModelName + State -> State (ResourceName, Version, Color); rail Property -> State */
    private static void kItemTag(CompoundTag t) {
        if (t.contains("Property", Tag.TAG_COMPOUND)) {
            CompoundTag st = railState(t.getCompound("Property"), t.getCompound("State"), true);
            t.remove("Property");
            t.put("State", st);
        } else if (t.contains("ModelName", Tag.TAG_STRING) || t.contains("State", Tag.TAG_COMPOUND)) {
            CompoundTag st = t.getCompound("State").copy();
            String model = t.getString("ModelName");
            if (!model.isEmpty()) st.putString("ResourceName", model);
            completeState(st, true);
            t.remove("ModelName");
            t.put("State", st);
        }
    }

    /** K bucket: damage = liquid level, tag = ItemStack of the liquid block; 1.12: damage 15 - level, {type, temperture} */
    private static RtmItem bucket(int damage, CompoundTag t, LegacyWorld w) {
        CompoundTag nt = new CompoundTag();
        String liquid = "";
        if (t.contains("id", Tag.TAG_ANY_NUMERIC)) {
            String n = w.itemName(t.getShort("id"));
            if (n != null) liquid = LegacyIds.path(n);
        }
        switch (liquid) {
            case "pigIron_L" -> { nt.putString("type", "PIG_IRON"); nt.putFloat("temperture", 1200.0F); }
            case "steel_L" -> { nt.putString("type", "STEEL"); nt.putFloat("temperture", 1500.0F); }
            case "slag" -> { nt.putString("type", "SLAG"); nt.putFloat("temperture", 1000.0F); }
            default -> nt = null;
        }
        return new RtmItem("rtm:bucket_liquid", nt == null ? 0 : 15 - damage, nt);
    }

    /** {@code mappedId}: the 1.20.4 item it becomes after vanilla's item fixes (LegacyConverter#postStacks), or null */
    private static CompoundTag placeholderItem(String legacyName, int damage, CompoundTag tag, LegacyWorld w, String mappedId) {
        CompoundTag legacy = new CompoundTag();
        legacy.putString(LegacyConverter.PLACEHOLDER_KEY_NAME, legacyName);
        legacy.putInt("Meta", damage);
        legacy.putString("Source", w.source.name);
        if (tag != null) legacy.put("Tag", tag.copy());
        if (mappedId != null) legacy.putString("MappedId", mappedId);
        CompoundTag nt = new CompoundTag();
        nt.put(LegacyConverter.PLACEHOLDER_KEY, legacy);
        nt.put("display", displayName((LegacyIds.isRtmName(legacyName) ? "Legacy RTM item: " : "Legacy item: ") + legacyName + ":" + damage));
        return nt;
    }

    private static CompoundTag displayName(String s) {
        CompoundTag d = new CompoundTag();
        d.putString("Name", Component.Serializer.toJson(Component.literal(s)));
        return d;
    }

    /** the registry name of an old stack's id (numeric 1.7.10 ids through the world's Forge table) */
    static String stackName(CompoundTag stack, LegacyWorld w) {
        Tag id = stack.get("id");
        if (id instanceof NumericTag n) return w.itemName(n.getAsInt());
        return id != null ? id.getAsString() : null;
    }

    /**
     * Before vanilla's fixers (item stacks in vanilla containers, entities, player inventories): RTM items -> port id,
     * metadata into tag.Damage (vanilla's flattening fix drops the stack Damage of items it does not know); other mods'
     * numeric ids -> their name (vanilla then removes them, so no wrong vanilla item appears). Vanilla items are left
     * to vanilla.
     */
    static void preFixStack(CompoundTag stack, LegacyWorld w, int version) {
        String name = stackName(stack, w);
        if (name == null) {
            // a numeric id the world's table no longer maps (mod removed): nothing in the old game; vanilla's table
            // would turn e.g. 165 into slime_block. Kept as a placeholder item.
            if (stack.get("id") instanceof NumericTag n && n.getAsInt() != 0) {
                CompoundTag tag = stack.contains("tag", Tag.TAG_COMPOUND) ? stack.getCompound("tag") : null;
                stack.putString("id", "rtm:legacy_placeholder");
                stack.put("tag", placeholderItem("#" + n.getAsInt(), stack.getShort("Damage"), tag, w, null));
                stack.remove("Damage");
                w.stats.inc("placeholder item #" + n.getAsInt());
            }
            return;
        }
        if (LegacyIds.isRtmName(name)) {
            int damage = stack.getShort("Damage");
            CompoundTag tag = stack.contains("tag", Tag.TAG_COMPOUND) ? stack.getCompound("tag") : null;
            RtmItem it = rtmItem(name, damage, tag, w);
            stack.remove("Damage");
            if (it == null) {
                stack.putString("id", "rtm:legacy_placeholder");
                stack.put("tag", placeholderItem(name, damage, tag, w, null));
                w.stats.inc("placeholder item " + name + ":" + damage);
                return;
            }
            stack.putString("id", it.id());
            CompoundTag nt = it.tag() == null ? new CompoundTag() : it.tag();
            if (it.meta() != 0) nt.putInt("Damage", it.meta());
            else nt.remove("Damage");
            convertNested(nt, w, version);
            convertDataMaps(nt, w);
            if (nt.isEmpty()) stack.remove("tag");
            else stack.put("tag", nt);
            w.stats.inc("item " + it.id());
        } else if (!name.startsWith("minecraft:")) {
            int damage = stack.getShort("Damage");
            CompoundTag tag = stack.contains("tag", Tag.TAG_COMPOUND) ? stack.getCompound("tag") : null;
            String mapped = LegacyModContent.itemId(name, damage);
            if (mapped != null) {
                // another mod's item from the LegacyModContent table: its 1.20.4 id, if vanilla's item fixes leave
                // that id as is; otherwise a placeholder that becomes the item after them (LegacyConverter#postStacks)
                stack.remove("Damage");
                w.stats.inc("mapped item " + name + ":" + damage);
                if (LegacyModContent.survivesVanillaFixes(mapped, version)) {
                    stack.putString("id", mapped);
                } else {
                    stack.putString("id", "rtm:legacy_placeholder");
                    stack.put("tag", placeholderItem(name, damage, tag, w, mapped));
                    LegacyConverter.POST_STACKS.get()[0] = true;
                }
                return;
            }
            stack.putString("id", "rtm:legacy_placeholder");
            stack.put("tag", placeholderItem(name, damage, tag, w, null));
            stack.remove("Damage");
            w.stats.inc("placeholder item " + name + ":" + damage);
        } else if (stack.get("id") instanceof NumericTag) {
            stack.putString("id", name); // vanilla: same as vanilla's numeric table, but by name
        }
    }

    /**
     * An item stack inside RTM data (inserted after vanilla's fixers): complete conversion to the 1.20.4 format.
     * {@code itemUtil}: RTM's own ItemUtil format (int Count, stack-level Damage = metadata).
     * Returns null to remove the stack.
     */
    static CompoundTag modernStack(CompoundTag stack, LegacyWorld w, int version, boolean itemUtil) {
        String name = stackName(stack, w);
        if (name == null && stack.get("id") instanceof NumericTag n && n.getAsInt() != 0) name = "#" + n.getAsInt(); // unnamed id: placeholder
        if (name == null || name.isEmpty()) return null;
        int count = stack.getInt("Count");
        int damage = stack.getShort("Damage");
        CompoundTag tag = stack.contains("tag", Tag.TAG_COMPOUND) ? stack.getCompound("tag") : null;
        CompoundTag out = new CompoundTag();
        if (stack.contains("Slot")) out.put("Slot", stack.get("Slot").copy());
        if (LegacyIds.isRtmName(name)) {
            RtmItem it = rtmItem(name, damage, tag, w);
            CompoundTag nt;
            String id;
            int meta;
            if (it == null) {
                id = "rtm:legacy_placeholder";
                nt = placeholderItem(name, damage, tag, w, null);
                meta = 0;
                w.stats.inc("placeholder item " + name + ":" + damage);
            } else {
                id = it.id();
                nt = it.tag() == null ? new CompoundTag() : it.tag();
                meta = it.meta();
                convertNested(nt, w, version);
                w.stats.inc("item " + id);
            }
            if (meta != 0) nt.putInt("Damage", meta);
            else nt.remove("Damage");
            out.putString("id", id);
            if (itemUtil) {
                out.putInt("Count", count);
                out.putShort("Damage", (short) meta);
            } else {
                out.putByte("Count", (byte) count);
            }
            if (!nt.isEmpty()) out.put("tag", nt);
            return out;
        }
        if (!name.startsWith("minecraft:")) {
            String mapped = LegacyModContent.itemId(name, damage);
            if (mapped == null) {
                w.stats.inc("placeholder item " + name + ":" + damage);
                out.putString("id", "rtm:legacy_placeholder");
                if (itemUtil) {
                    out.putInt("Count", count);
                    out.putShort("Damage", (short) 0);
                } else {
                    out.putByte("Count", (byte) count);
                }
                out.put("tag", placeholderItem(name, damage, tag, w, null));
                return out;
            }
            // another mod's item from the LegacyModContent table (already the 1.20.4 format: no vanilla fixes)
            w.stats.inc("mapped item " + name + ":" + damage);
            out.putString("id", mapped);
            if (itemUtil) {
                out.putInt("Count", count);
                out.putShort("Damage", (short) 0);
            } else {
                out.putByte("Count", (byte) count);
            }
            if (tag != null && !tag.isEmpty()) out.put("tag", tag.copy());
            return out;
        }
        // vanilla item: vanilla's own item stack fixes (flattening, tags) from the world's version
        CompoundTag in = new CompoundTag();
        in.putString("id", name);
        in.putByte("Count", (byte) count);
        in.putShort("Damage", (short) damage);
        if (tag != null) in.put("tag", tag.copy());
        Tag fixed = DataFixers.getDataFixer().update(References.ITEM_STACK, new Dynamic<>(NbtOps.INSTANCE, (Tag) in),
                version, SharedConstants.getCurrentVersion().getDataVersion().getVersion()).getValue();
        if (!(fixed instanceof CompoundTag f)) return null;
        out.putString("id", f.getString("id"));
        if (itemUtil) {
            out.putInt("Count", count);
            out.putShort("Damage", (short) f.getCompound("tag").getInt("Damage"));
        } else {
            out.putByte("Count", (byte) count);
        }
        if (f.contains("tag", Tag.TAG_COMPOUND) && !f.getCompound("tag").isEmpty()) out.put("tag", f.getCompound("tag"));
        return out;
    }

    /** item stacks in an RTM item tag (cargo Items) */
    private static void convertNested(CompoundTag tag, LegacyWorld w, int version) {
        if (tag.contains("Items", Tag.TAG_LIST)) {
            convertStackList(tag.getList("Items", Tag.TAG_COMPOUND), w, version, true);
        }
    }

    /** converts a list of stacks in place (removing unknown ones); Count type decides the format */
    static void convertStackList(ListTag list, LegacyWorld w, int version, boolean itemUtilIfIntCount) {
        for (int i = list.size() - 1; i >= 0; i--) {
            CompoundTag s = list.getCompound(i);
            boolean itemUtil = itemUtilIfIntCount && s.getTagType("Count") == Tag.TAG_INT;
            CompoundTag c = modernStack(s, w, version, itemUtil);
            if (c == null) list.remove(i);
            else list.set(i, c);
        }
    }

    // ================================================================== resource states / DataMap

    /** fill what the port needs in a 1.7.10 ResourceState compound: Color (K drew 0 and less without a colour), optionally Version */
    static void completeState(CompoundTag st, boolean version) {
        if (st.getInt("Color") <= 0) st.putInt("Color", WHITE);
        if (!st.contains("Name", Tag.TAG_STRING)) st.putString("Name", "no_name");
        if (!st.contains("DataMap", Tag.TAG_COMPOUND)) {
            CompoundTag dm = new CompoundTag();
            dm.put("DataList", new ListTag());
            st.put("DataMap", dm);
        }
        if (version && !st.contains("Version")) st.putInt("Version", RTMCore.BUILD_NO);
    }

    /**
     * KaizPatchX DataMap entries: namespace folded into the key ("ns:name", K DataKey compat key), entries without the
     * SAVE flag dropped (K skipped them when loading on the server), entries of unknown types dropped (K skipped them,
     * the port would throw). Applied to every "DataMap" compound below {@code nbt}.
     */
    static void convertDataMaps(CompoundTag nbt, LegacyWorld w) {
        for (String key : nbt.getAllKeys()) {
            Tag t = nbt.get(key);
            if (t instanceof CompoundTag c) {
                if (key.equals("DataMap") && c.contains("DataList", Tag.TAG_LIST)) {
                    fixDataList(c.getList("DataList", Tag.TAG_COMPOUND), w);
                } else {
                    convertDataMaps(c, w);
                }
            } else if (t instanceof ListTag l && l.getElementType() == Tag.TAG_COMPOUND) {
                for (int i = 0; i < l.size(); i++) convertDataMaps(l.getCompound(i), w);
            }
        }
    }

    private static void fixDataList(ListTag list, LegacyWorld w) {
        for (int i = list.size() - 1; i >= 0; i--) {
            CompoundTag e = list.getCompound(i);
            if (w.is1710()) {
                String ns = e.getString("Namespace");
                if (!ns.isEmpty()) {
                    e.putString("Name", ns + ":" + e.getString("Name"));
                    e.remove("Namespace");
                }
                if ((e.getInt("Flag") & 2) == 0) {
                    list.remove(i);
                    continue;
                }
            }
            if (!knownDataType(e.getString("Type"), e.getInt("Flag"))) {
                w.stats.inc("dropped DataMap entry of type " + e.getString("Type"));
                list.remove(i);
            }
        }
    }

    /** a DataMap entry type the port can read (DataEntry.getEntry returns null for others, DataMap would throw) */
    private static boolean knownDataType(String type, int flag) {
        try {
            return DataEntry.getEntry(type, "", flag) != null;
        } catch (RuntimeException e) {
            return true; // a known type that just cannot parse the empty sample value
        }
    }

    /** K RailProperty {RailModel, BlockName, BlockMetadata int, BlockHeight, AutoSplit} (+ K State) -> ResourceStateRail */
    static CompoundTag railState(CompoundTag property, CompoundTag kState, boolean is1710) {
        CompoundTag st = kState == null ? new CompoundTag() : kState.copy();
        st.putString("ResourceName", property.contains("RailModel") ? property.getString("RailModel") : "1067mm_Wood");
        st.putString("BlockName", LegacyIds.nbtBlockName(property.getString("BlockName"), is1710));
        st.putByte("BlockMetadata", (byte) property.getInt("BlockMetadata"));
        st.putFloat("BlockHeight", property.getFloat("BlockHeight"));
        if (property.contains("AutoSplit")) st.putBoolean("AutoSplit", property.getBoolean("AutoSplit"));
        completeState(st, true);
        return st;
    }

    // ================================================================== tile entities

    /** 1.7.10 MapColor.getMapColorForBlockColored(meta).colorValue */
    private static final int[] WOOL_MAP_COLORS = {0xFFFFFF, 0xD87F33, 0xB24CD8, 0x6699D8, 0xE5E533, 0x7FCC19, 0xF27FA5,
            0x4C4C4C, 0x999999, 0x4C7F99, 0x7F3FB2, 0x334CB2, 0x664C33, 0x667F33, 0x993333, 0x191919};

    static String poleModel(int meta) {
        return switch (meta) {
            case 1 -> "LinePoleFrame01";
            case 2 -> "LinePole02";
            case 3 -> "SignalPole01";
            default -> "LinePole01";
        };
    }

    /** K getDefaultName() of tile entities with a top-level ModelName */
    private static String kDefaultModel(String key, int meta) {
        return switch (key) {
            case "tecrossinggate" -> "CrossingGate01R";
            case "fluorescent" -> meta >= 2 ? (meta == 2 ? "Fluorescent01Broken" : "FluorescentCovered01") : "Fluorescent01";
            case "telight" -> "SearchLight01";
            case "tepipe" -> LegacyOriginalRtm.pipeModel(meta);
            case "teplantornament" -> "Tree01";
            case "tepoint" -> "Point01A";
            case "tepole" -> "LinePole01";
            case "tescaffold" -> "Scaffold01";
            case "tescaffoldstairs" -> "ScaffoldStair01";
            case "teturnstile" -> "Turnstile01";
            case "teconnector", "teconnectorin", "teconnectorout" -> meta < 6 ? "Input01" : "Output01";
            case "teinsulator" -> "Insulator01";
            case "tespeaker" -> "Speaker01";
            case "teticketvendor" -> "Vendor01";
            default -> "";
        };
    }

    /**
     * An RTM tile entity -> the port's format, or null (drop). {@code blockLegacyName/blockMeta}: the old block at
     * its position (null when unknown, e.g. a signal's BaseBlockData). The id is already known to be RTM's.
     */
    static CompoundTag tileEntity(CompoundTag te, String key, String blockLegacyName, int blockMeta, LegacyWorld w, int version) {
        CompoundTag t = te.copy();
        boolean k = w.is1710();
        boolean slope = key.equals("terailslopecore");
        if (k && key.equals("teconnector")) key = blockMeta < 6 ? "teconnectorin" : "teconnectorout";
        else if (slope) key = "terailcore";
        else if (key.equals("terailslopebase")) key = "terailbase";
        t.putString("id", LegacyIds.tileId(key));
        if (k) {
            kTileEntity(t, key, blockLegacyName, blockMeta, w, version);
            if (slope) LegacyOriginalRtm.slopeRail(t);
        }
        else {
            if (t.contains("BaseBlockData", Tag.TAG_COMPOUND)) {
                CompoundTag base = nestedTileEntity(t.getCompound("BaseBlockData"), w, version);
                if (base != null) t.put("BaseBlockData", base);
                else t.remove("BaseBlockData");
            }
        }
        if (t.contains("Items", Tag.TAG_LIST)) convertStackList(t.getList("Items", Tag.TAG_COMPOUND), w, version, true);
        convertDataMaps(t, w);
        return t;
    }

    /** a tile entity stored inside another one (signal BaseBlockData): RTM -> converted, vanilla -> vanilla's fixer */
    private static CompoundTag nestedTileEntity(CompoundTag nested, LegacyWorld w, int version) {
        String id = nested.getString("id");
        String key = LegacyIds.rtmTileKey(id, w.is1710());
        if (key != null) return tileEntity(nested, key, null, 0, w, version);
        Tag fixed = DataFixers.getDataFixer().update(References.BLOCK_ENTITY, new Dynamic<>(NbtOps.INSTANCE, (Tag) nested.copy()),
                version, SharedConstants.getCurrentVersion().getDataVersion().getVersion()).getValue();
        return fixed instanceof CompoundTag c && BuiltInRegistries.BLOCK_ENTITY_TYPE.containsKey(ResourceLocation.tryParse(c.getString("id"))) ? c : null;
    }

    private static void kTileEntity(CompoundTag t, String key, String blockName, int meta, LegacyWorld w, int version) {
        if (key.equals("teminiature")) {
            // K TileEntityMiniature: "Scale" is the miniature scale (K TileEntityPlaceable read the same key; K
            // RenderMiniature used neither that nor RotationPitch / RotationRoll): keep Scale, no placeable rotation
            t.remove("RotationPitch");
            t.remove("RotationRoll");
            LegacyMiniatureStore.inline(t, w);
            return;
        }
        // TileEntityPlaceable: K RotationPitch / RotationRoll / Scale -> apRotX / apRotZ / apScale
        rename(t, "RotationPitch", "apRotX");
        rename(t, "RotationRoll", "apRotZ");
        rename(t, "Scale", "apScale");
        String path = blockName == null ? "" : LegacyIds.path(blockName);
        switch (key) {
            case "terailcore", "terailsectioncore", "terailswitchcore", "teturntablecore" -> {
                LegacyOriginalRtm.rail(t, key, path);
                if (t.contains("Property", Tag.TAG_COMPOUND)) {
                    t.put("State", railState(t.getCompound("Property"), t.contains("State", Tag.TAG_COMPOUND) ? t.getCompound("State") : null, true));
                    t.remove("Property");
                }
                ListTag subs = t.getList("SubRails", Tag.TAG_COMPOUND);
                for (int i = 0; i < subs.size(); i++) {
                    CompoundTag s = subs.getCompound(i);
                    if (s.contains("RailModel")) subs.set(i, railState(s, s.contains("State", Tag.TAG_COMPOUND) ? s.getCompound("State") : null, true));
                }
            }
            case "tesignal" -> {
                CompoundTag st = t.getCompound("State").copy();
                String model = t.getString("modelName");
                if (!model.isEmpty()) st.putString("ResourceName", model);
                String base = t.getString("blockName");
                if (base.isEmpty()) base = "RTM:linePole"; // K getRenderBlock() falls back to linePole
                st.putString("BlockName", LegacyIds.nbtBlockName(base, true));
                st.putByte("BlockMetadata", (byte) meta);
                completeState(st, true);
                t.put("State", st);
                t.remove("modelName");
                t.remove("blockName");
                if (t.contains("BaseBlockData", Tag.TAG_COMPOUND)) {
                    CompoundTag b = t.getCompound("BaseBlockData");
                    String bid = b.getString("id");
                    String bkey = LegacyIds.rtmTileKey(bid, true);
                    // the base TE is the one of the replaced block: its meta = the signal block's meta (K setOrigBlock)
                    CompoundTag nb = bkey != null ? tileEntity(b, bkey, base, meta, w, version) : nestedTileEntity(b, w, version);
                    if (nb != null) t.put("BaseBlockData", nb);
                    else t.remove("BaseBlockData");
                } else {
                    // the pole keeps the meta it had before the signal was put on it
                    CompoundTag pole = LegacyOriginalRtm.poleTile(base, t.getInt("x"), t.getInt("y"), t.getInt("z"));
                    if (pole != null) t.put("BaseBlockData", tileEntity(pole, "tepole", base, meta, w, version));
                }
            }
            case "terailroadsign", "tesignboard", "teflag" -> {
                // the port reads textureName / name / TextureName while State.Version < 1: keep Version absent
                CompoundTag st = t.getCompound("State").copy();
                completeState(st, false);
                t.put("State", st);
                // signs of early versions name their texture without its folder
                if (key.equals("terailroadsign") && !t.getString("textureName").isEmpty()) {
                    t.putString("textureName", RRSConfig.fixName(t.getString("textureName")));
                } else if (key.equals("tesignboard") && !t.getString("name").isEmpty()) {
                    t.putString("name", SignboardConfig.fixName(t.getString("name")));
                }
                if (key.equals("terailroadsign") && !t.contains("Yaw")) {
                    // K: rotation of old signs from the block meta, applied on the first update (yawFixed = has Yaw)
                    t.putFloat("Yaw", -(float) meta * 90.0F);
                }
            }
            default -> {
                if (t.contains("ModelName", Tag.TAG_STRING) || hasKDefault(key)) {
                    String model = t.getString("ModelName");
                    CompoundTag st = t.getCompound("State").copy();
                    if (model.isEmpty()) {
                        model = kDefaultModel(key, meta);
                        if (key.equals("tepole") && path.equals("linePole")) model = poleModel(meta);
                        if (key.equals("tepole") && path.equals("framework")) {
                            model = "IronFrame01";
                            st.putInt("Color", WOOL_MAP_COLORS[meta & 15]);
                        }
                        if (key.equals("tescaffold") || key.equals("tescaffoldstairs")) st.putInt("Color", WOOL_MAP_COLORS[meta & 15]);
                    }
                    if (key.equals("teticketvendor") && model.equals("Turnstile01")) model = "Vendor01"; // K read fix
                    if (!model.isEmpty()) st.putString("ResourceName", model);
                    completeState(st, true);
                    t.put("State", st);
                    t.remove("ModelName");
                }
                if (key.startsWith("teconnector")) t.remove("blockMeta");
                if (key.equals("tepipe")) LegacyOriginalRtm.pipeDirection(t, meta);
                if (t.contains("connections", Tag.TAG_LIST)) {
                    // per-connection ModelName: the port's Connection reads it while its State has no Version
                    ListTag cons = t.getList("connections", Tag.TAG_COMPOUND);
                    for (int i = 0; i < cons.size(); i++) {
                        CompoundTag c = cons.getCompound(i);
                        if (!c.contains("State")) {
                            CompoundTag st = new CompoundTag();
                            st.putInt("Color", WHITE);
                            c.put("State", st);
                        }
                    }
                }
            }
        }
    }

    private static boolean hasKDefault(String key) {
        return !kDefaultModel(key, 0).isEmpty();
    }

    private static void rename(CompoundTag t, String from, String to) {
        if (t.contains(from) && !t.contains(to)) {
            t.put(to, t.get(from));
        }
        t.remove(from);
    }

    // ================================================================== entities

    /** vanilla Entity base data of a 1.7.10 / 1.12 save -> 1.20.4 (what vanilla's fixers do for every entity) */
    static void modernEntityBase(CompoundTag e) {
        if (e.contains("UUIDMost", Tag.TAG_ANY_NUMERIC) && e.contains("UUIDLeast", Tag.TAG_ANY_NUMERIC)) {
            e.putUUID("UUID", new UUID(e.getLong("UUIDMost"), e.getLong("UUIDLeast")));
            e.remove("UUIDMost");
            e.remove("UUIDLeast");
        }
        if (e.contains("CustomName", Tag.TAG_STRING)) {
            String name = e.getString("CustomName");
            if (name.isEmpty()) e.remove("CustomName");
            else if (!name.startsWith("{") && !name.startsWith("\"")) {
                e.putString("CustomName", Component.Serializer.toJson(Component.literal(name)));
            }
        }
        e.remove("Dimension");
        e.remove("Riding");
        e.remove("Passengers");
        e.remove("PersistentIDMSB");
        e.remove("PersistentIDLSB");
    }

    /** port entity id of a K "RTM.E.Train" (one class in K): the model's trainType, as A/the port's ItemTrain does */
    static String trainEntityId(String model) {
        waitForModelPacks();
        String sub = null;
        try {
            ResourceSet<?> set = ModelPackManager.INSTANCE.allModelSetMap.getOrDefault(RTMResource.TRAIN_EC.parent, Map.of()).get(model);
            if (set != null && set.getConfig() instanceof TrainConfig cfg) sub = cfg.getSubType();
        } catch (RuntimeException e) {
            RTMCore.LOGGER.warn("[RTM world conversion] train model {}: {}", model, e.toString());
        }
        if (sub == null) return "rtm:diesel_car";
        return switch (sub) {
            case "EC" -> "rtm:electric_car";
            case "Test" -> "rtm:test_car";
            case "CC" -> "rtm:freight_car";
            case "TC" -> "rtm:tanker";
            default -> "rtm:diesel_car";
        };
    }

    private static void waitForModelPacks() {
        long end = System.currentTimeMillis() + 180_000L;
        while (!ModelPackManager.INSTANCE.modelLoaded && System.currentTimeMillis() < end) {
            try {
                Thread.sleep(100L);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return;
            }
        }
    }

    /** an RTM entity -> port format, or null for a placeholder; DROP handled by the caller */
    static CompoundTag entity(CompoundTag e, String targetId, LegacyWorld w, int version) {
        CompoundTag t = e.copy();
        modernEntityBase(t);
        if (w.is1710()) {
            boolean installed = targetId.equals("rtm:atc") || targetId.equals("rtm:train_detector") || targetId.equals("rtm:bumping_post");
            boolean train = (targetId.endsWith("_car") && !targetId.equals("rtm:car")) || targetId.equals("rtm:tanker");
            // vehicles, cargo with model, NPC: K kept the model in ModelName like installed objects
            installed |= targetId.equals("rtm:car") || targetId.equals("rtm:ship") || targetId.equals("rtm:plane")
                    || targetId.equals("rtm:container") || targetId.equals("rtm:artillery") || targetId.equals("rtm:npc") || targetId.equals("rtm:motorman");
            if (installed || train) {
                String model = t.contains("trainName") ? t.getString("trainName") : t.getString("ModelName");
                CompoundTag st = t.getCompound("State").copy();
                if (!model.isEmpty()) st.putString("ResourceName", model);
                completeState(st, true);
                t.remove("trainName");
                t.remove("ModelName");
                if (train) {
                    trainStates(t.getString("byteArray"), st);
                    t.remove("byteArray");
                    // FormationEntry (incl. K FormationSize, used when the formation is missing) is kept as it is
                }
                t.put("State", st);
                if (installed) {
                    for (String s : new String[]{"PositionX", "PositionY", "PositionZ", "RotationYaw", "RotationPitch"}) t.remove(s);
                }
            }
            if (t.contains("connections", Tag.TAG_LIST)) {
                ListTag cons = t.getList("connections", Tag.TAG_COMPOUND);
                for (int i = 0; i < cons.size(); i++) {
                    CompoundTag c = cons.getCompound(i);
                    if (!c.contains("State")) {
                        CompoundTag st = new CompoundTag();
                        st.putInt("Color", WHITE);
                        c.put("State", st);
                    }
                }
            }
        }
        if (t.contains("Items", Tag.TAG_LIST)) convertStackList(t.getList("Items", Tag.TAG_COMPOUND), w, version, true);
        convertDataMaps(t, w);
        t.putString("id", targetId);
        return t;
    }

    /** K byteArray: Base64 of 16 TrainState bytes (index = TrainStateType.id) -> port DataMap Int entries */
    private static void trainStates(String b64, CompoundTag state) {
        byte[] bytes;
        try {
            bytes = b64.isEmpty() ? new byte[16] : Base64.getMimeDecoder().decode(b64);
        } catch (IllegalArgumentException ex) {
            bytes = new byte[16];
        }
        ListTag list = state.getCompound("DataMap").getList("DataList", Tag.TAG_COMPOUND);
        for (TrainState.TrainStateType type : TrainState.TrainStateType.values()) {
            String name = type.toString();
            boolean present = false;
            for (int i = 0; i < list.size(); i++) if (list.getCompound(i).getString("Name").equals(name)) present = true;
            if (present) continue;
            CompoundTag entry = new CompoundTag();
            entry.putString("Name", name);
            entry.putString("Type", "Int");
            entry.putInt("Flag", 3);
            entry.putInt("Data", type.id >= 0 && type.id < bytes.length ? bytes[type.id] : 0);
            list.add(entry);
        }
        CompoundTag dm = state.getCompound("DataMap");
        dm.put("DataList", list);
        state.put("DataMap", dm);
    }

    /** an RTM entity without a port equivalent: inert placeholder keeping the converted base data + original NBT */
    static CompoundTag placeholderEntity(CompoundTag e, LegacyWorld w) {
        CompoundTag t = new CompoundTag();
        CompoundTag base = e.copy();
        modernEntityBase(base);
        for (String k : new String[]{"Pos", "Rotation", "UUID"}) if (base.contains(k)) t.put(k, base.get(k).copy());
        t.putString("id", "rtm:legacy_placeholder");
        CompoundTag legacy = new CompoundTag();
        legacy.putString(LegacyConverter.PLACEHOLDER_KEY_NAME, e.getString("id"));
        legacy.putString("Source", w.source.name);
        legacy.put("Entity", e.copy());
        t.put(LegacyConverter.PLACEHOLDER_KEY, legacy);
        return t;
    }

    static UUID uuidOf(CompoundTag converted) {
        return converted.hasUUID("UUID") ? converted.getUUID("UUID") : null;
    }

    static int[] uuidArray(UUID u) {
        return UUIDUtil.uuidToIntArray(u);
    }
}
