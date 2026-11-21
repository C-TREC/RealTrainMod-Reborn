package tw.com.c_trec.rtmr.compat.legacy;

import com.mojang.serialization.Dynamic;
import it.unimi.dsi.fastutil.objects.Object2IntMap;
import tw.com.c_trec.rtmr.ngtlib.block.LegacyLight;
import tw.com.c_trec.rtmr.mixin.BlockStateDataAccessor;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/**
 * 1.12 {@code IBlockState#getProperties()} for pack scripts: an ordered map (1.12 BlockStateContainer sorts properties
 * by name) from {@link LegacyProperty} to the 1.12 value of the state's legacy (id, meta).
 * <p>
 * Values behave like 1.12: {@code color} -> {@link DyeColor} (scripts call EnumDyeColor#getMetadata), {@code facing}
 * -> {@link Direction}, numbers -> Integer, true/false -> Boolean, other enums -> {@link LegacyEnumValue}.
 * The 1.12 state of a (id, meta) comes from the flattening table: the old state strings of that key; when several
 * old states share a key (pane / fence connections, stair shapes: computed by getActualState in 1.12, not stored)
 * the one with the unconnected / straight values is the meta state (= what World#getBlockState returned in 1.12).
 * Blocks that did not exist before 1.13 (and RTM's own blocks) give their 1.20.4 properties, without the port's
 * {@code light} property (not a 1.12 property).
 */
public final class LegacyBlockProperties {
    /** 1.12 EnumDyeColor names by metadata (DyeColor id = 1.12 metadata) */
    public static final String[] DYE_NAMES_1122 = {"white", "orange", "magenta", "light_blue", "yellow", "lime", "pink",
            "gray", "silver", "cyan", "purple", "blue", "brown", "green", "red", "black"};

    private static Map<Integer, CompoundTag> metaStates;
    private static final Map<BlockState, Map<LegacyProperty, Object>> CACHE = new java.util.concurrent.ConcurrentHashMap<>();
    private static final Set<String> CANONICAL = Set.of("false", "none", "straight", "left");

    private LegacyBlockProperties() {
    }

    /** a 1.12 property key: equal by name (1.12 scripts only read names / pass them back) */
    public static final class LegacyProperty {
        private final String name;

        LegacyProperty(String name) {
            this.name = name;
        }

        public String getName() {
            return this.name;
        }

        /** IProperty#getName (1.12 SRG) */
        public String func_177701_a() {
            return this.name;
        }

        @Override
        public boolean equals(Object o) {
            return o instanceof LegacyProperty p && p.name.equals(this.name);
        }

        @Override
        public int hashCode() {
            return this.name.hashCode();
        }

        @Override
        public String toString() {
            return this.name;
        }
    }

    /** a 1.12 enum property value without a 1.20.4 class (half, shape, variant, ...): IStringSerializable */
    public static final class LegacyEnumValue {
        private final String name;

        LegacyEnumValue(String name) {
            this.name = name;
        }

        public String getName() {
            return this.name;
        }

        /** IStringSerializable#getName (1.12 SRG) */
        public String func_176610_l() {
            return this.name;
        }

        public String name() {
            return this.name.toUpperCase(Locale.ROOT);
        }

        @Override
        public boolean equals(Object o) {
            return o instanceof LegacyEnumValue v && v.name.equals(this.name);
        }

        @Override
        public int hashCode() {
            return this.name.hashCode();
        }

        @Override
        public String toString() {
            return this.name;
        }
    }

    /** 1.12 getProperties() of a 1.20.4 state, unmodifiable */
    public static Map<LegacyProperty, Object> of(BlockState state) {
        return CACHE.computeIfAbsent(state, LegacyBlockProperties::compute);
    }

    private static Map<LegacyProperty, Object> compute(BlockState state) {
        Map<LegacyProperty, Object> out = new LinkedHashMap<>();
        LegacyBlocks.LegacyBlock lb = LegacyBlocks.blockOf(state);
        CompoundTag props = null;
        if (lb != null) {
            Map<Integer, CompoundTag> m = metaStates();
            props = m.get(lb.id << 4 | LegacyBlocks.metaOf(state));
            if (props == null) props = m.get(lb.id << 4); // 1.12 getStateFromMeta: unknown meta -> default state
        }
        if (props != null) {
            for (String k : new TreeMap<>(toStrings(props)).keySet()) {
                out.put(new LegacyProperty(k), value(k, props.getString(k)));
            }
        } else if (lb == null) {
            TreeMap<String, Property<?>> sorted = new TreeMap<>();
            for (Property<?> p : state.getProperties()) {
                if (p != LegacyLight.LIGHT) sorted.put(p.getName(), p);
            }
            for (Property<?> p : sorted.values()) {
                Object v = state.getValue(p);
                if (v instanceof StringRepresentable sr && !(v instanceof Direction) && !(v instanceof DyeColor)) {
                    v = new LegacyEnumValue(sr.getSerializedName());
                }
                out.put(new LegacyProperty(p.getName()), v);
            }
        }
        return Collections.unmodifiableMap(out);
    }

    private static Map<String, String> toStrings(CompoundTag props) {
        Map<String, String> m = new HashMap<>();
        for (String k : props.getAllKeys()) m.put(k, props.getString(k));
        return m;
    }

    static Object value(String key, String v) {
        if (v.equals("true") || v.equals("false")) return Boolean.valueOf(v);
        if (!v.isEmpty() && v.chars().allMatch(Character::isDigit)) return Integer.valueOf(v);
        if (key.equals("color")) {
            for (int i = 0; i < DYE_NAMES_1122.length; i++) if (DYE_NAMES_1122[i].equals(v)) return DyeColor.byId(i);
        }
        if (key.equals("facing")) {
            Direction d = Direction.byName(v);
            if (d != null) return d;
        }
        return new LegacyEnumValue(v);
    }

    /** id << 4 | meta -> the Properties tag of the meta state (see the class comment) */
    private static synchronized Map<Integer, CompoundTag> metaStates() {
        if (metaStates != null) return metaStates;
        Map<Integer, List<CompoundTag>> all = new HashMap<>();
        for (Object2IntMap.Entry<Dynamic<?>> e : BlockStateDataAccessor.rtm$getIdByOld().object2IntEntrySet()) {
            Object v = e.getKey().getValue();
            if (!(v instanceof CompoundTag t)) continue;
            all.computeIfAbsent(e.getIntValue(), k -> new ArrayList<>()).add(t.getCompound("Properties"));
        }
        Map<Integer, CompoundTag> m = new HashMap<>();
        all.forEach((key, list) -> {
            CompoundTag best = null;
            int bestScore = -1;
            String bestText = null;
            for (CompoundTag c : list) {
                int score = 0;
                for (String k : c.getAllKeys()) if (c.getTagType(k) == Tag.TAG_STRING && CANONICAL.contains(c.getString(k))) score++;
                String text = new TreeMap<>(toStrings(c)).toString();
                if (score > bestScore || (score == bestScore && text.compareTo(bestText) < 0)) {
                    best = c;
                    bestScore = score;
                    bestText = text;
                }
            }
            m.put(key, best);
        });
        metaStates = m;
        return m;
    }
}
