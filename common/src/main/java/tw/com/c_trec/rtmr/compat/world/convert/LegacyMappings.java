package tw.com.c_trec.rtmr.compat.world.convert;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.brigadier.StringReader;
import com.mojang.serialization.JsonOps;
import jp.ngt.rtm.RTMConfig;
import jp.ngt.rtm.RTMCore;
import dev.architectury.platform.Platform;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.nbt.TagParser;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;

import java.io.IOException;
import java.io.Reader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.stream.Stream;

/**
 * Pluggable restore of other mods' placeholders: old {@code modid:name[@meta]} (+ optional
 * tile entity / NBT condition) -> 1.20.4 block state / item / entity, with NBT transform rules and an optional Java hook.
 * <p>
 * Sources, first match wins: Java restorers ({@link LegacyRestore#registerBlockRestorer} / {@link
 * LegacyRestore#registerEntityRestorer} / {@link LegacyRestore#registerItemRestorer}), {@code config/rtm_legacy_mappings/*.json}
 * (user), {@code data/<ns>/rtm_legacy_mappings/*.json} of every mod / data pack (a port ships its own; RTM ships the
 * Eki Mod table), then (option {@code Legacy/autoRestoreSameName}, off by default) the block / item of the same id.
 * A mapping whose target is not registered (mod not installed) is kept but inactive, one whose target is empty is skipped:
 * the list of what is left has such ({@link LegacyRemainingBlocks}). Format: docs/legacy-mappings.md.
 */
public final class LegacyMappings {
    public static final String DIR = "rtm_legacy_mappings";

    public enum Kind {BLOCK, ITEM, ENTITY}

    /**
     * a block placeholder restored by Java code: true when it set the block (the store entry is archived then).
     * {@link #accepts}: would it restore this entry now (offline check for scan / restore / retries)? A restorer that
     * knows an entry cannot be converted (unsupported content) says no, so the entry is not counted as a failure.
     */
    @FunctionalInterface
    public interface BlockRestorer {
        boolean restore(ServerLevel level, LegacyPlaceholderStore.Entry entry);

        default boolean accepts(LegacyPlaceholderStore.Entry entry) {
            return true;
        }
    }

    /** an entity placeholder ({@code Legacy = {Name, Source, Entity}}) restored by Java code: the new entity (not added yet) or null */
    @FunctionalInterface
    public interface EntityRestorer {
        Entity restore(ServerLevel level, CompoundTag legacy);
    }

    /** {@code "hook": "<id>"} of a json mapping: adjusts the result (state / nbt / stack) or vetoes it (false) */
    @FunctionalInterface
    public interface Hook {
        boolean apply(HookContext ctx);
    }

    public static final class HookContext {
        public final Kind kind;
        public final ServerLevel level;
        /** block: its position; entity: the placeholder's block position; item: null */
        public final BlockPos pos;
        public final String name;
        public final int meta;
        public final String source;
        /** old tile entity / item tag / entity NBT (read only), or null */
        public final CompoundTag original;
        /** the result: block state (blocks), NBT for the block entity / item tag / entity (null = none), item stack (items) */
        public BlockState state;
        public CompoundTag nbt;
        public ItemStack stack;

        HookContext(Kind kind, ServerLevel level, BlockPos pos, String name, int meta, String source, CompoundTag original) {
            this.kind = kind;
            this.level = level;
            this.pos = pos;
            this.name = name;
            this.meta = meta;
            this.source = source;
            this.original = original;
        }
    }

    // ================================================================== one mapping

    static final class Mapping {
        final String origin;
        final Kind kind;
        final String from;
        final int meta; // -1: any
        String source;
        String whenTile;
        final Map<String, String> whenNbt = new LinkedHashMap<>();
        ResourceLocation target;
        final Map<String, String> properties = new LinkedHashMap<>();
        final Map<String, Map<String, String>> metaProperties = new LinkedHashMap<>();
        boolean copyAll;
        final List<JsonObject> rules = new ArrayList<>();
        String hook;
        boolean updateShape = true;
        boolean active;
        String inactiveReason;

        Mapping(String origin, Kind kind, String from, int meta) {
            this.origin = origin;
            this.kind = kind;
            this.from = from;
            this.meta = meta;
        }

        boolean matches(int meta, String source, CompoundTag original) {
            if (this.meta >= 0 && this.meta != meta) return false;
            if (this.source != null && !this.source.equals(source)) return false;
            if (this.whenTile != null && (original == null || !this.whenTile.equals(original.getString("id")))) return false;
            for (Map.Entry<String, String> e : this.whenNbt.entrySet()) {
                Tag t = original == null ? null : get(original, e.getKey());
                if (t == null || !t.getAsString().equals(e.getValue())) return false;
            }
            return true;
        }

        String describe() {
            return this.target + " (" + this.origin + ")";
        }
    }

    /** an immutable set of loaded mappings, indexed by old name (exact, or "namespace:*") */
    static final class Index {
        final Map<String, List<Mapping>> blocks = new HashMap<>();
        final Map<String, List<Mapping>> items = new HashMap<>();
        final Map<String, List<Mapping>> entities = new HashMap<>();
        final List<String> report = new ArrayList<>();
        int active, inactive, errors, empty;

        Map<String, List<Mapping>> of(Kind k) {
            return k == Kind.BLOCK ? this.blocks : k == Kind.ITEM ? this.items : this.entities;
        }
    }

    private static final Map<String, List<BlockRestorer>> BLOCK_RESTORERS = new java.util.concurrent.ConcurrentHashMap<>();
    private static final Map<String, List<EntityRestorer>> ENTITY_RESTORERS = new java.util.concurrent.ConcurrentHashMap<>();
    private static final Map<String, Hook> HOOKS = new java.util.concurrent.ConcurrentHashMap<>();
    private static volatile Index index = new Index();

    private LegacyMappings() {
    }

    // ================================================================== API

    static void registerBlockRestorer(Collection<String> names, BlockRestorer r) {
        for (String n : names) BLOCK_RESTORERS.computeIfAbsent(n, k -> new CopyOnWriteArrayList<>()).add(r);
    }

    static void registerEntityRestorer(Collection<String> names, EntityRestorer r) {
        for (String n : names) ENTITY_RESTORERS.computeIfAbsent(n, k -> new CopyOnWriteArrayList<>()).add(r);
    }

    public static void registerHook(String id, Hook hook) {
        HOOKS.put(id, hook);
    }

    // ================================================================== loading

    public static Path configDir() {
        return Platform.getConfigFolder().resolve(DIR);
    }

    /** (re)loads config + data mappings; the registries are complete then. Returns the report lines. */
    public static synchronized List<String> reload(MinecraftServer server) {
        Index idx = new Index();
        Path dir = configDir();
        try {
            Files.createDirectories(dir);
            try (Stream<Path> s = Files.list(dir)) {
                for (Path f : s.filter(p -> p.getFileName().toString().endsWith(".json")).sorted().toList()) {
                    try (Reader r = Files.newBufferedReader(f)) {
                        parse(idx, "config/" + DIR + "/" + f.getFileName(), JsonParser.parseReader(r));
                    } catch (IOException | RuntimeException e) {
                        idx.errors++;
                        idx.report.add("error in " + f.getFileName() + ": " + e.getMessage());
                        RTMCore.LOGGER.error("[RTM legacy mappings] {}", f, e);
                    }
                }
            }
        } catch (IOException e) {
            RTMCore.LOGGER.error("[RTM legacy mappings] cannot read {}", dir, e);
        }
        if (server != null) {
            Map<ResourceLocation, Resource> res = new TreeMap<>(server.getResourceManager().listResources(DIR, rl -> rl.getPath().endsWith(".json")));
            for (Map.Entry<ResourceLocation, Resource> e : res.entrySet()) {
                try (Reader r = e.getValue().openAsReader()) {
                    parse(idx, "data " + e.getKey(), JsonParser.parseReader(r));
                } catch (IOException | RuntimeException ex) {
                    idx.errors++;
                    idx.report.add("error in " + e.getKey() + ": " + ex.getMessage());
                    RTMCore.LOGGER.error("[RTM legacy mappings] {}", e.getKey(), ex);
                }
            }
        }
        idx.report.add(0, String.format("legacy mappings: %d active, %d inactive (target not installed), %d errors", idx.active, idx.inactive, idx.errors));
        index = idx;
        RTMCore.LOGGER.info("[RTM legacy mappings] {}", idx.report.get(0));
        return idx.report;
    }

    static void parse(Index idx, String origin, JsonElement root) {
        JsonArray list;
        if (root.isJsonArray()) list = root.getAsJsonArray();
        else if (root.isJsonObject() && root.getAsJsonObject().has("mappings")) list = root.getAsJsonObject().getAsJsonArray("mappings");
        else throw new IllegalArgumentException("expected an array or {\"mappings\": [...]}");
        int before = idx.active + idx.inactive, emptyBefore = idx.empty;
        for (JsonElement el : list) {
            // a comma left after the last entry
            if (el.isJsonNull()) continue;
            JsonObject o = el.getAsJsonObject();
            List<String> froms = new ArrayList<>();
            JsonElement f = o.get("from");
            if (f == null) throw new IllegalArgumentException("mapping without \"from\": " + o);
            if (f.isJsonArray()) f.getAsJsonArray().forEach(x -> froms.add(x.getAsString()));
            else froms.add(f.getAsString());
            if (isEmpty(o.get("block"))) {
                idx.empty++;
                continue;
            }
            Kind kind;
            String target;
            if (o.has("block")) {
                kind = Kind.BLOCK;
                target = o.get("block").getAsString();
            } else if (o.has("item")) {
                kind = Kind.ITEM;
                target = o.get("item").getAsString();
            } else if (o.has("entity")) {
                kind = Kind.ENTITY;
                target = o.get("entity").getAsString();
            } else {
                throw new IllegalArgumentException("mapping without \"block\" / \"item\" / \"entity\": " + o);
            }
            for (String from : froms) {
                int at = from.lastIndexOf('@');
                String name = at < 0 ? from : from.substring(0, at);
                String m = at < 0 ? "*" : from.substring(at + 1);
                int meta = m.equals("*") ? -1 : Integer.parseInt(m);
                Mapping mp = build(origin, kind, name, meta, target, o);
                idx.of(kind).computeIfAbsent(name, k -> new ArrayList<>()).add(mp);
                count(idx, mp);
                // what was written by hand can be misspelled
                if (!mp.active && origin.startsWith("config/")) idx.report.add("  " + from + ": " + mp.inactiveReason);
                // a block mapping with "item": true / "<id>" also maps the item stacks of the same old id
                if (kind == Kind.BLOCK && o.has("withItem")) {
                    JsonElement wi = o.get("withItem");
                    String itemTarget = wi.isJsonPrimitive() && wi.getAsJsonPrimitive().isBoolean()
                            ? (wi.getAsBoolean() ? withoutState(target) : null) : wi.getAsString();
                    if (itemTarget != null) {
                        JsonObject io = new JsonObject();
                        if (o.has("source")) io.add("source", o.get("source"));
                        if (o.has("itemNbt")) io.add("nbt", o.get("itemNbt"));
                        Mapping im = build(origin, Kind.ITEM, name, meta, itemTarget, io);
                        idx.items.computeIfAbsent(name, k -> new ArrayList<>()).add(im);
                        count(idx, im);
                    }
                }
            }
        }
        int empty = idx.empty - emptyBefore;
        idx.report.add(origin + ": " + (idx.active + idx.inactive - before) + " mappings" + (empty == 0 ? "" : ", " + empty + " not filled in"));
    }

    static boolean isEmpty(JsonElement target) {
        return target != null && target.isJsonPrimitive() && target.getAsString().isBlank();
    }

    private static String withoutState(String block) {
        int open = block.indexOf('[');
        return open < 0 ? block : block.substring(0, open);
    }

    /** the properties in {@code minecraft:oak_stairs[facing=east,half=top]}; false when they are not written like that */
    private static boolean readState(String block, Map<String, String> properties) {
        int open = block.indexOf('[');
        if (open < 0) return true;
        if (!block.endsWith("]")) return false;
        for (String property : block.substring(open + 1, block.length() - 1).split(",")) {
            int equals = property.indexOf('=');
            if (equals < 1) return false;
            properties.put(property.substring(0, equals).trim(), property.substring(equals + 1).trim());
        }
        return true;
    }

    private static void count(Index idx, Mapping mp) {
        if (mp.active) idx.active++;
        else {
            idx.inactive++;
        }
    }

    private static Mapping build(String origin, Kind kind, String name, int meta, String target, JsonObject o) {
        Mapping mp = new Mapping(origin, kind, name, meta);
        if (o.has("source")) mp.source = o.get("source").getAsString();
        if (o.has("when")) {
            JsonObject w = o.getAsJsonObject("when");
            if (w.has("tile")) mp.whenTile = w.get("tile").getAsString();
            if (w.has("nbt")) w.getAsJsonObject("nbt").entrySet().forEach(e -> mp.whenNbt.put(e.getKey(), e.getValue().getAsString()));
        }
        String id = kind == Kind.BLOCK ? withoutState(target).trim() : target;
        mp.target = kind != Kind.BLOCK || readState(target.trim(), mp.properties) ? ResourceLocation.tryParse(id) : null;
        if (o.has("properties")) o.getAsJsonObject("properties").entrySet().forEach(e -> mp.properties.put(e.getKey(), e.getValue().getAsString()));
        if (o.has("metaProperties")) {
            for (Map.Entry<String, JsonElement> e : o.getAsJsonObject("metaProperties").entrySet()) {
                Map<String, String> table = new LinkedHashMap<>();
                JsonElement v = e.getValue();
                if (v.isJsonArray()) {
                    JsonArray a = v.getAsJsonArray();
                    for (int i = 0; i < a.size(); i++) if (!a.get(i).isJsonNull()) table.put(Integer.toString(i), a.get(i).getAsString());
                } else {
                    v.getAsJsonObject().entrySet().forEach(x -> table.put(x.getKey(), x.getValue().getAsString()));
                }
                mp.metaProperties.put(e.getKey(), table);
            }
        }
        if (o.has("nbt")) {
            JsonElement n = o.get("nbt");
            if (n.isJsonPrimitive() && n.getAsString().equals("copy")) mp.copyAll = true;
            else for (JsonElement r : n.getAsJsonArray()) {
                JsonObject ro = r.getAsJsonObject();
                if (ro.has("copyAll")) mp.copyAll = ro.get("copyAll").getAsBoolean();
                else mp.rules.add(ro);
            }
        }
        if (o.has("hook")) mp.hook = o.get("hook").getAsString();
        if (o.has("updateShape")) mp.updateShape = o.get("updateShape").getAsBoolean();
        // registered target? (otherwise kept, inactive: the mod is not installed yet)
        if (mp.target == null) {
            mp.inactiveReason = "bad id " + target;
        } else if (kind == Kind.BLOCK && !BuiltInRegistries.BLOCK.containsKey(mp.target)) {
            mp.inactiveReason = "block " + id + " not installed";
        } else if (kind == Kind.ITEM && !BuiltInRegistries.ITEM.containsKey(mp.target)) {
            mp.inactiveReason = "item " + target + " not installed";
        } else if (kind == Kind.ENTITY && !BuiltInRegistries.ENTITY_TYPE.containsKey(mp.target)) {
            mp.inactiveReason = "entity " + target + " not installed";
        } else if (kind == Kind.BLOCK) {
            // properties must exist on the block
            Block b = BuiltInRegistries.BLOCK.get(mp.target);
            for (String p : mp.properties.keySet()) if (b.getStateDefinition().getProperty(p) == null) mp.inactiveReason = "no property " + p + " on " + target;
            for (String p : mp.metaProperties.keySet()) if (b.getStateDefinition().getProperty(p) == null) mp.inactiveReason = "no property " + p + " on " + target;
        }
        mp.active = mp.inactiveReason == null;
        if (!mp.active && mp.inactiveReason.startsWith("no property")) {
            RTMCore.LOGGER.warn("[RTM legacy mappings] {} {}: {}", origin, name, mp.inactiveReason);
        }
        return mp;
    }

    // ================================================================== lookup

    private static List<Mapping> candidates(Map<String, List<Mapping>> m, String name) {
        List<Mapping> exact = m.get(name);
        int c = name.indexOf(':');
        List<Mapping> ns = c > 0 ? m.get(name.substring(0, c) + ":*") : null;
        if (ns == null) return exact == null ? List.of() : exact;
        if (exact == null) return ns;
        List<Mapping> all = new ArrayList<>(exact);
        all.addAll(ns);
        return all;
    }

    /** the first active mapping (exact meta before "any meta") */
    static Mapping find(Kind kind, String name, int meta, String source, CompoundTag original) {
        List<Mapping> list = candidates(index.of(kind), name);
        if (list.isEmpty()) return null;
        for (int pass = 0; pass < 2; pass++) {
            for (Mapping mp : list) {
                if (!mp.active || (pass == 0) == (mp.meta < 0)) continue;
                if (mp.matches(meta, source, original)) return mp;
            }
        }
        return null;
    }

    /** cheap pre-filter: may a placeholder of this old name be restored now (any meta / condition)? */
    static boolean mayRestoreBlock(String name) {
        if (hasRestorer(BLOCK_RESTORERS, name)) return true;
        for (Mapping mp : candidates(index.blocks, name)) if (mp.active) return true;
        return RTMConfig.autoRestoreSameName && sameNameBlock(name) != null;
    }

    /**
     * offline check of one stored entry (restore command, before backing up): would {@link #restoreBlock} restore it now?
     * Java restorers count as yes unless they decline the entry ({@link BlockRestorer#accepts}); a mapping whose hook mod is missing / whose target block
     * is not installed, an unmet condition, or nothing at all count as no.
     */
    static boolean wouldRestoreBlock(LegacyPlaceholderStore.Entry e) {
        for (BlockRestorer r : restorers(BLOCK_RESTORERS, e.name())) if (r.accepts(e)) return true;
        Mapping mp = find(Kind.BLOCK, e.name(), e.meta(), e.source(), e.tileEntity());
        if (mp != null) {
            return blockState(mp, e.meta()) != null && (mp.hook == null || HOOKS.containsKey(mp.hook));
        }
        return RTMConfig.autoRestoreSameName && e.meta() == 0 && e.tileEntity() == null && sameNameBlock(e.name()) != null;
    }

    /**
     * the target of an inactive block mapping of {@code name@meta} whose block is not installed (yet), or null: content
     * made of that block converts once its mod is installed (C&amp;B bits wait for it instead of becoming stone)
     */
    static String waitingTarget(String name, int meta, String source) {
        for (Mapping mp : candidates(index.blocks, name)) {
            if (mp.active || mp.target == null || BuiltInRegistries.BLOCK.containsKey(mp.target)) continue;
            if ((mp.meta < 0 || mp.meta == meta) && (mp.source == null || mp.source.equals(source))) return mp.target.toString();
        }
        return null;
    }

    static boolean anyBlockRestore() {
        return !BLOCK_RESTORERS.isEmpty() || !index.blocks.isEmpty() || RTMConfig.autoRestoreSameName;
    }

    private static boolean hasRestorer(Map<String, ?> m, String name) {
        if (m.containsKey(name)) return true;
        int c = name.indexOf(':');
        return c > 0 && m.containsKey(name.substring(0, c) + ":*");
    }

    private static <T> List<T> restorers(Map<String, List<T>> m, String name) {
        List<T> out = new ArrayList<>();
        List<T> a = m.get(name);
        if (a != null) out.addAll(a);
        int c = name.indexOf(':');
        if (c > 0 && m.get(name.substring(0, c) + ":*") != null) out.addAll(m.get(name.substring(0, c) + ":*"));
        return out;
    }

    /** what restores {@code name@meta} now (scan): "java", the mapping's target + origin, "same name", or null */
    static String describe(Kind kind, String name, int meta, String source) {
        if (kind == Kind.BLOCK && hasRestorer(BLOCK_RESTORERS, name)) return "java restorer";
        if (kind == Kind.ENTITY && hasRestorer(ENTITY_RESTORERS, name)) return "java restorer";
        List<Mapping> list = candidates(index.of(kind), name);
        for (int pass = 0; pass < 2; pass++) {
            for (Mapping mp : list) {
                if (!mp.active || (pass == 0) == (mp.meta < 0)) continue;
                if ((mp.meta < 0 || mp.meta == meta) && (mp.source == null || mp.source.equals(source))) {
                    return mp.describe() + (mp.whenTile != null || !mp.whenNbt.isEmpty() ? " [conditional]" : "");
                }
            }
        }
        if (RTMConfig.autoRestoreSameName && meta == 0) {
            if (kind == Kind.BLOCK && sameNameBlock(name) != null) return "same name";
            if (kind == Kind.ITEM && sameNameItem(name) != null) return "same name";
        }
        return null;
    }

    /** namespaces (lower case) that have an active mapping / restorer (tab completion) */
    static List<String> mappedNamespaces() {
        java.util.TreeSet<String> out = new java.util.TreeSet<>();
        Index idx = index;
        for (Map<String, List<Mapping>> m : List.of(idx.blocks, idx.items, idx.entities)) {
            m.forEach((k, v) -> {
                if (v.stream().anyMatch(x -> x.active)) out.add(namespace(k));
            });
        }
        BLOCK_RESTORERS.keySet().forEach(k -> out.add(namespace(k)));
        ENTITY_RESTORERS.keySet().forEach(k -> out.add(namespace(k)));
        return new ArrayList<>(out);
    }

    static String namespace(String name) {
        int c = name.indexOf(':');
        return (c >= 0 ? name.substring(0, c) : "#").toLowerCase(java.util.Locale.ROOT);
    }

    static List<String> report() {
        return index.report;
    }

    // ================================================================== same name (option, off by default)

    private static Block sameNameBlock(String name) {
        ResourceLocation rl = ResourceLocation.tryParse(name);
        if (rl == null || rl.getNamespace().equals(RTMCore.MODID) || !BuiltInRegistries.BLOCK.containsKey(rl)) return null;
        return BuiltInRegistries.BLOCK.get(rl);
    }

    private static Item sameNameItem(String name) {
        ResourceLocation rl = ResourceLocation.tryParse(name);
        if (rl == null || rl.getNamespace().equals(RTMCore.MODID) || !BuiltInRegistries.ITEM.containsKey(rl)) return null;
        return BuiltInRegistries.ITEM.get(rl);
    }

    // ================================================================== apply: blocks

    /**
     * How every stored placeholder of one old name@meta@source without a tile entity restores (the same for all of them,
     * worked out once per chunk instead of per block): the state before the neighbour shape update, and the archive
     * reason {@link #restoreBlock} would give.
     */
    record Plan(BlockState state, boolean updateShape, String reason, String to) {
    }

    /** {@link #plan}: nothing restores such entries now */
    static final Plan NOT_NOW = new Plan(null, false, null, null);

    /**
     * the {@link Plan} of entries without a tile entity, {@link #NOT_NOW}, or null when they need {@link #restoreBlock}
     * one by one (a Java restorer, a hook, NBT rules)
     */
    static Plan plan(String name, int meta, String source) {
        if (hasRestorer(BLOCK_RESTORERS, name)) return null;
        Mapping mp = find(Kind.BLOCK, name, meta, source, null);
        BlockState state;
        String why;
        if (mp != null) {
            if (mp.hook != null || mp.copyAll || !mp.rules.isEmpty()) return null;
            state = blockState(mp, meta);
            if (state == null) return NOT_NOW;
            why = "mapping " + mp.origin;
        } else if (RTMConfig.autoRestoreSameName && meta == 0 && sameNameBlock(name) != null) {
            state = sameNameBlock(name).defaultBlockState();
            why = "same name";
        } else {
            return NOT_NOW;
        }
        String to = BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString();
        return new Plan(state, mp == null || mp.updateShape, "restored: " + why + " -> " + to, to);
    }

    /** restores one stored placeholder block; returns a short description of what it became, or null (kept) */
    static String restoreBlock(ServerLevel level, LegacyPlaceholderStore.Entry e) {
        for (BlockRestorer r : restorers(BLOCK_RESTORERS, e.name())) {
            if (r.restore(level, e)) {
                LegacyPlaceholderStore.markRestored(level, e.pos(), "java restorer");
                return "java restorer";
            }
        }
        Mapping mp = find(Kind.BLOCK, e.name(), e.meta(), e.source(), e.tileEntity());
        BlockState state;
        CompoundTag nbt = null;
        String why;
        if (mp != null) {
            state = blockState(mp, e.meta());
            if (state == null) return null;
            if (mp.copyAll || !mp.rules.isEmpty()) nbt = transform(mp, e.tileEntity());
            if (mp.hook != null) {
                Hook h = HOOKS.get(mp.hook);
                if (h == null) return null; // the hook's mod is not installed (yet)
                HookContext ctx = new HookContext(Kind.BLOCK, level, e.pos(), e.name(), e.meta(), e.source(),
                        e.tileEntity() == null ? null : e.tileEntity().copy());
                ctx.state = state;
                ctx.nbt = nbt;
                if (!h.apply(ctx) || ctx.state == null) return null;
                state = ctx.state;
                nbt = ctx.nbt;
            }
            why = "mapping " + mp.origin;
        } else if (RTMConfig.autoRestoreSameName && e.meta() == 0 && e.tileEntity() == null && sameNameBlock(e.name()) != null) {
            state = sameNameBlock(e.name()).defaultBlockState();
            why = "same name";
        } else {
            return null;
        }
        BlockPos pos = e.pos();
        // archive first: the placeholder's onRemove then finds no entry
        LegacyPlaceholderStore.markRestored(level, pos, why + " -> " + BuiltInRegistries.BLOCK.getKey(state.getBlock()));
        level.removeBlockEntity(pos);
        if (mp == null || mp.updateShape) state = Block.updateFromNeighbourShapes(state, level, pos);
        level.setBlock(pos, state, Block.UPDATE_CLIENTS);
        if (nbt != null) {
            BlockEntity be = level.getBlockEntity(pos);
            if (be != null) {
                nbt.putInt("x", pos.getX());
                nbt.putInt("y", pos.getY());
                nbt.putInt("z", pos.getZ());
                be.load(nbt);
                be.setChanged();
            }
        }
        return BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString();
    }

    /**
     * the plain state an active json block mapping gives an old block name + metadata (no tile entity, rules or hook;
     * e.g. a 1.7.10 microblock material), or null when none applies
     */
    static BlockState mappedState(String name, int meta, String source) {
        Mapping mp = find(Kind.BLOCK, name, meta, source, null);
        if (mp == null || mp.target == null || mp.hook != null || !mp.rules.isEmpty() || !BuiltInRegistries.BLOCK.containsKey(mp.target)) return null;
        return blockState(mp, meta);
    }

    static BlockState blockState(Mapping mp, int meta) {
        BlockState s = BuiltInRegistries.BLOCK.get(mp.target).defaultBlockState();
        for (Map.Entry<String, String> p : mp.properties.entrySet()) s = with(s, p.getKey(), p.getValue());
        for (Map.Entry<String, Map<String, String>> p : mp.metaProperties.entrySet()) {
            String v = p.getValue().get(Integer.toString(meta));
            if (v == null) v = p.getValue().get("*");
            if (v != null) s = with(s, p.getKey(), v);
        }
        return s;
    }

    private static BlockState with(BlockState s, String prop, String value) {
        Property<?> p = s.getBlock().getStateDefinition().getProperty(prop);
        return p == null ? s : set(s, p, value);
    }

    private static <T extends Comparable<T>> BlockState set(BlockState s, Property<T> p, String value) {
        Optional<T> v = p.getValue(value);
        if (v.isEmpty()) {
            RTMCore.LOGGER.warn("[RTM legacy mappings] {} has no value {}={}", BuiltInRegistries.BLOCK.getKey(s.getBlock()), p.getName(), value);
            return s;
        }
        return s.setValue(p, v.get());
    }

    // ================================================================== apply: items

    /** the restored stack of another mod's placeholder item, or null */
    static ItemStack restoreStack(ItemStack stack, ServerLevel level) {
        CompoundTag legacy = stack.getTag().getCompound(LegacyConverter.PLACEHOLDER_KEY);
        String name = legacy.getString(LegacyConverter.PLACEHOLDER_KEY_NAME);
        int meta = legacy.getInt("Meta");
        String source = legacy.getString("Source");
        CompoundTag tag = legacy.contains("Tag", Tag.TAG_COMPOUND) ? legacy.getCompound("Tag") : null;
        Mapping mp = find(Kind.ITEM, name, meta, source, tag);
        ItemStack out;
        if (mp != null) {
            out = new ItemStack(BuiltInRegistries.ITEM.get(mp.target), stack.getCount());
            if (mp.copyAll || !mp.rules.isEmpty()) {
                CompoundTag t = transform(mp, tag);
                if (!t.isEmpty()) out.setTag(t);
            }
            if (mp.hook != null) {
                Hook h = HOOKS.get(mp.hook);
                if (h == null) return null;
                HookContext ctx = new HookContext(Kind.ITEM, level, null, name, meta, source, tag == null ? null : tag.copy());
                ctx.stack = out;
                ctx.nbt = out.getTag();
                if (!h.apply(ctx) || ctx.stack == null || ctx.stack.isEmpty()) return null;
                out = ctx.stack;
            }
        } else if (RTMConfig.autoRestoreSameName && meta == 0 && (tag == null || tag.isEmpty()) && sameNameItem(name) != null) {
            out = new ItemStack(sameNameItem(name), stack.getCount());
        } else {
            return null;
        }
        if (out.isEmpty()) return null;
        archive(level, "item x" + stack.getCount(), legacy, BuiltInRegistries.ITEM.getKey(out.getItem()).toString());
        return out;
    }

    // ================================================================== apply: entities

    /** another mod's entity placeholder: the new entity (not added yet), or null */
    static Entity restoreEntity(ServerLevel level, LegacyPlaceholders.EntityLegacyPlaceholder p) {
        CompoundTag legacy = p.getLegacyData();
        String name = legacy.getString(LegacyConverter.PLACEHOLDER_KEY_NAME);
        for (EntityRestorer r : restorers(ENTITY_RESTORERS, name)) {
            Entity e = r.restore(level, legacy.copy());
            if (e != null) {
                archive(level, "entity", legacy, BuiltInRegistries.ENTITY_TYPE.getKey(e.getType()).toString());
                return e;
            }
        }
        CompoundTag old = legacy.contains("Entity", Tag.TAG_COMPOUND) ? legacy.getCompound("Entity") : null;
        Mapping mp = find(Kind.ENTITY, name, 0, legacy.getString("Source"), old);
        if (mp == null) return null;
        CompoundTag t = transform(mp, old);
        if (mp.hook != null) {
            Hook h = HOOKS.get(mp.hook);
            if (h == null) return null;
            HookContext ctx = new HookContext(Kind.ENTITY, level, p.blockPosition(), name, 0, legacy.getString("Source"), old == null ? null : old.copy());
            ctx.nbt = t;
            if (!h.apply(ctx) || ctx.nbt == null) return null;
            t = ctx.nbt;
        }
        t.putString("id", mp.target.toString());
        t.remove("UUID");
        t.remove("Pos");
        Optional<Entity> e = EntityType.create(t, level);
        if (e.isEmpty()) return null;
        Entity ent = e.get();
        ent.moveTo(p.getX(), p.getY(), p.getZ(), p.getYRot(), p.getXRot());
        archive(level, "entity", legacy, mp.target.toString());
        return ent;
    }

    // ================================================================== NBT rules

    /** {@code copyAll} start + rules: copy / move / set / remove (dotted paths into compounds) */
    static CompoundTag transform(Mapping mp, CompoundTag original) {
        CompoundTag src = original == null ? new CompoundTag() : original;
        CompoundTag out = mp.copyAll ? src.copy() : new CompoundTag();
        for (JsonObject r : mp.rules) {
            if (r.has("copy")) {
                Tag t = get(src, r.get("copy").getAsString());
                if (t != null) put(out, r.has("to") ? r.get("to").getAsString() : r.get("copy").getAsString(), t.copy());
            } else if (r.has("move")) {
                String from = r.get("move").getAsString();
                Tag t = get(src, from);
                remove(out, from);
                if (t != null) put(out, r.get("to").getAsString(), t.copy());
            } else if (r.has("set")) {
                Tag t;
                if (r.has("snbt")) t = snbt(r.get("snbt").getAsString());
                else t = JsonOps.INSTANCE.convertTo(NbtOps.INSTANCE, r.get("value"));
                if (t != null) put(out, r.get("set").getAsString(), t);
            } else if (r.has("remove")) {
                remove(out, r.get("remove").getAsString());
            }
        }
        return out;
    }

    private static Tag snbt(String s) {
        try {
            return new TagParser(new StringReader(s)).readValue();
        } catch (com.mojang.brigadier.exceptions.CommandSyntaxException e) {
            RTMCore.LOGGER.warn("[RTM legacy mappings] bad snbt {}: {}", s, e.getMessage());
            return null;
        }
    }

    static Tag get(CompoundTag c, String path) {
        String[] parts = path.split("\\.");
        Tag t = c;
        for (String p : parts) {
            if (!(t instanceof CompoundTag ct) || !ct.contains(p)) return null;
            t = ct.get(p);
        }
        return t;
    }

    private static void put(CompoundTag c, String path, Tag v) {
        String[] parts = path.split("\\.");
        CompoundTag cur = c;
        for (int i = 0; i < parts.length - 1; i++) {
            if (!cur.contains(parts[i], Tag.TAG_COMPOUND)) cur.put(parts[i], new CompoundTag());
            cur = cur.getCompound(parts[i]);
        }
        cur.put(parts[parts.length - 1], v);
    }

    private static void remove(CompoundTag c, String path) {
        String[] parts = path.split("\\.");
        CompoundTag cur = c;
        for (int i = 0; i < parts.length - 1; i++) {
            if (!cur.contains(parts[i], Tag.TAG_COMPOUND)) return;
            cur = cur.getCompound(parts[i]);
        }
        cur.remove(parts[parts.length - 1]);
    }

    // ================================================================== archive of items / entities

    /** restored items / entities: their original data is appended to {@code <world>/rtm_legacy/restored/items_entities.snbt} */
    static void archive(ServerLevel level, String kind, CompoundTag legacy, String to) {
        if (level == null) return;
        Path f = level.getServer().getWorldPath(net.minecraft.world.level.storage.LevelResource.ROOT)
                .resolve("rtm_legacy/restored/items_entities.snbt");
        String line = System.currentTimeMillis() + "\t" + kind + "\t" + to + "\t" + legacy + System.lineSeparator();
        synchronized (LegacyMappings.class) {
            try {
                Files.createDirectories(f.getParent());
                Files.writeString(f, line, java.nio.charset.StandardCharsets.UTF_8,
                        java.nio.file.StandardOpenOption.CREATE, java.nio.file.StandardOpenOption.APPEND);
            } catch (IOException e) {
                RTMCore.LOGGER.error("[RTM legacy mappings] cannot write {}", f, e);
            }
        }
    }
}
