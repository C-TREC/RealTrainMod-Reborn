package tw.com.c_trec.rtmr.compat.world.convert;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import jp.ngt.rtm.RTMCore;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;

import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * A world's own table for block ids its id table no longer names (a removed mod, or raw ids an editor wrote).
 * Numeric ids only mean something inside one world, so the table is a file of that world, read before its chunks are
 * converted: {@code <world>/rtm_legacy_numeric_ids.json}
 * <pre>
 * {"blocks": [
 *   {"id": 183, "dimension": "minecraft:the_nether", "to": "minecraft:netherrack"},
 *   {"id": 193, "to": "#193"},
 *   {"id": 168, "meta": 2, "to": "#168:2"}
 * ]}
 * </pre>
 * {@code to} uses the targets of {@link LegacyModContent}: a block state, or {@code #id[:meta]} = a pre-1.13 vanilla
 * block left to vanilla's own upgrade (the old meta unless given). {@code meta} (0-15) and {@code dimension} (one id or
 * a list) are optional; the first matching rule wins. Without a rule, an unnamed id stays a placeholder.
 */
final class LegacyNumericIds {
    static final String FILE = "rtm_legacy_numeric_ids.json";
    static final LegacyNumericIds NONE = new LegacyNumericIds(List.of());

    private record Rule(int meta, Set<ResourceKey<Level>> dimensions, LegacyModContent.Target target) {
    }

    /** rules per id (null: none) */
    private final List<Rule>[] rules;

    @SuppressWarnings("unchecked")
    private LegacyNumericIds(List<Object[]> parsed) {
        this.rules = new List[4096];
        for (Object[] p : parsed) {
            int id = (Integer) p[0];
            if (this.rules[id] == null) this.rules[id] = new ArrayList<>();
            this.rules[id].add((Rule) p[1]);
        }
    }

    boolean isEmpty() {
        for (List<Rule> r : this.rules) if (r != null) return false;
        return true;
    }

    /** the target of an unnamed block id, or null (placeholder) */
    LegacyModContent.Target target(int id, int meta, ResourceKey<Level> dimension) {
        if (id < 0 || id >= 4096 || this.rules[id] == null) return null;
        for (Rule r : this.rules[id]) {
            if (r.meta >= 0 && r.meta != (meta & 15)) continue;
            if (r.dimensions != null && (dimension == null || !r.dimensions.contains(dimension))) continue;
            return r.target;
        }
        return null;
    }

    /** the table of the world at {@code root}; NONE when the file is missing; invalid rules are logged and skipped */
    static LegacyNumericIds load(Path root) {
        if (root == null) return NONE;
        Path file = root.resolve(FILE);
        if (!Files.isRegularFile(file)) return NONE;
        try (Reader r = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            return parse(JsonParser.parseReader(r), file.toString());
        } catch (IOException | RuntimeException e) {
            RTMCore.LOGGER.error("[RTM world conversion] {}: {}; unnamed ids stay placeholders", file, e.toString());
            return NONE;
        }
    }

    static LegacyNumericIds parse(JsonElement json, String source) {
        List<Object[]> parsed = new ArrayList<>();
        JsonArray blocks = json.getAsJsonObject().getAsJsonArray("blocks");
        if (blocks == null) return NONE;
        for (JsonElement e : blocks) {
            try {
                JsonObject o = e.getAsJsonObject();
                int id = o.get("id").getAsInt();
                if (id <= 0 || id >= 4096) throw new IllegalArgumentException("id out of range");
                int meta = o.has("meta") ? o.get("meta").getAsInt() : -1;
                if (meta > 15) throw new IllegalArgumentException("meta out of range");
                Set<ResourceKey<Level>> dims = null;
                if (o.has("dimension")) {
                    dims = new HashSet<>();
                    JsonElement d = o.get("dimension");
                    if (d.isJsonArray()) for (JsonElement x : d.getAsJsonArray()) dims.add(dimension(x.getAsString()));
                    else dims.add(dimension(d.getAsString()));
                }
                LegacyModContent.Target t = LegacyModContent.parseTarget(o.get("to").getAsString());
                if (t == null) throw new IllegalArgumentException("invalid target");
                parsed.add(new Object[]{id, new Rule(meta, dims, t)});
            } catch (RuntimeException ex) {
                RTMCore.LOGGER.error("[RTM world conversion] {}: rule {} skipped: {}", source, e, ex.getMessage());
            }
        }
        return parsed.isEmpty() ? NONE : new LegacyNumericIds(parsed);
    }

    private static ResourceKey<Level> dimension(String id) {
        return ResourceKey.create(Registries.DIMENSION, new ResourceLocation(id));
    }
}
