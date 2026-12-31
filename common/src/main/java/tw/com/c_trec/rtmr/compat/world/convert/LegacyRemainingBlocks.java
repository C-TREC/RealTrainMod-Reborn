package tw.com.c_trec.rtmr.compat.world.convert;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import jp.ngt.rtm.RTMCore;
import net.minecraft.server.MinecraftServer;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * {@code config/rtm_legacy_mappings/remaining_blocks.json}: a mapping file ({@link LegacyMappings}) with an entry for every
 * old block that nothing restores yet, in which only the new block has to be filled in. What is filled in is never changed,
 * and an empty entry goes only when something else restores its block now: one file serves all worlds of the game folder.
 */
final class LegacyRemainingBlocks {
    static final String FILE = "remaining_blocks.json";
    private static final String MAPPINGS = "mappings";
    private static final Gson GSON = new GsonBuilder().disableHtmlEscaping().create();
    private static final List<String> HELP = List.of(
            "Write the 1.20.1 block between the quotes after \"block\", for example minecraft:stone or minecraft:oak_stairs[facing=east]. Entries left empty stay as they are. Then run /rtm legacy reload and /rtm legacy restore.",
            "\"block\" の後の引用符の中に 1.20.1 のブロックを書きます。例：minecraft:stone、minecraft:oak_stairs[facing=east]。空のままの項目は変わりません。書き終えたら /rtm legacy reload と /rtm legacy restore を実行します。",
            "在 \"block\" 後面的引號裡填 1.20.1 的方塊，例如 minecraft:stone 或 minecraft:oak_stairs[facing=east]。留空的項目維持原樣。填完後執行 /rtm legacy reload 與 /rtm legacy restore。");

    /** {@code added}: entries that are new in the file, {@code empty}: all that are not filled in */
    record Result(int added, int empty) {
    }

    private LegacyRemainingBlocks() {
    }

    static Path file() {
        return LegacyMappings.configDir().resolve(FILE);
    }

    /** for a world that has placeholders, when nobody waits for the answer */
    static void writeFor(MinecraftServer server) {
        // what has been converted since the last save has no file yet
        LegacyPlaceholderStore.saveAll();
        try {
            Result result = write(LegacyCommands.scanStore(LegacyWorldConversion.root(server)));
            if (result.added > 0) RTMCore.LOGGER.info("[RTM legacy] {} old blocks without a new one were added to {}", result.added, file());
        } catch (IOException e) {
            RTMCore.LOGGER.error("[RTM legacy] cannot list the remaining blocks in {}", file(), e);
        }
    }

    /** brings the list up to date with what the scan found; a file that cannot be read is left alone */
    static synchronized Result write(LegacyCommands.ScanResult scan) throws IOException {
        Path file = file();
        JsonObject root = Files.exists(file) ? read(file) : empty();
        JsonArray mappings = root.getAsJsonArray(MAPPINGS);
        boolean isChanged = mappings.asList().removeIf(entry -> isDone(entry.getAsJsonObject()));
        Set<String> listed = new HashSet<>();
        for (JsonElement entry : mappings) addNames(entry.getAsJsonObject(), listed);
        int added = 0;
        for (LegacyCommands.Found found : scan.byId.values().stream()
                .sorted(Comparator.comparing(LegacyCommands.Found::name).thenComparingInt(LegacyCommands.Found::meta)).toList()) {
            if (found.left() == 0L || isListed(found, listed)) continue;
            mappings.add(entry(found));
            ++added;
        }
        if (isChanged || added > 0) save(file, root);
        int empty = 0;
        for (JsonElement entry : mappings) {
            if (LegacyMappings.isEmpty(entry.getAsJsonObject().get("block"))) ++empty;
        }
        return new Result(added, empty);
    }

    private static JsonObject empty() {
        JsonObject root = new JsonObject();
        root.add("help", GSON.toJsonTree(HELP));
        root.add(MAPPINGS, new JsonArray());
        return root;
    }

    private static JsonObject read(Path file) throws IOException {
        try {
            JsonElement root = JsonParser.parseString(Files.readString(file));
            if (root.isJsonObject() && root.getAsJsonObject().get(MAPPINGS) instanceof JsonArray list) {
                // a comma left after the last entry
                list.asList().removeIf(JsonElement::isJsonNull);
                if (list.asList().stream().allMatch(JsonElement::isJsonObject)) return root.getAsJsonObject();
            }
        } catch (JsonParseException e) {
            throw new IOException(FILE + " is not valid JSON: " + e.getMessage(), e);
        }
        throw new IOException(FILE + " has no list \"" + MAPPINGS + "\"");
    }

    private static void addNames(JsonObject entry, Set<String> listed) {
        String source = entry.has("source") ? entry.get("source").getAsString() : "";
        JsonElement from = entry.get("from");
        if (from == null) return;
        for (JsonElement name : from.isJsonArray() ? from.getAsJsonArray() : List.of(from)) {
            String text = name.getAsString();
            listed.add((text.indexOf('@') < 0 ? text + "@*" : text) + "\t" + source);
        }
    }

    /** an empty entry as {@link #entry} writes it whose block something else restores now */
    private static boolean isDone(JsonObject entry) {
        if (!LegacyMappings.isEmpty(entry.get("block")) || !(entry.get("from") instanceof JsonPrimitive from) || !(entry.get("source") instanceof JsonPrimitive source)) return false;
        String name = from.getAsString();
        int at = name.lastIndexOf('@');
        return at > 0 && name.substring(at + 1).matches("\\d+")
                && LegacyMappings.describe(LegacyMappings.Kind.BLOCK, name.substring(0, at), Integer.parseInt(name.substring(at + 1)), source.getAsString()) != null;
    }

    private static boolean isListed(LegacyCommands.Found found, Set<String> listed) {
        for (String meta : List.of(Integer.toString(found.meta()), "*")) {
            for (String source : List.of(found.source(), "")) {
                if (listed.contains(found.name() + "@" + meta + "\t" + source)) return true;
            }
        }
        return false;
    }

    /** the number of blocks and the place of one of them are for the reader only */
    private static JsonObject entry(LegacyCommands.Found found) {
        JsonObject entry = new JsonObject();
        entry.addProperty("from", found.name() + "@" + found.meta());
        entry.addProperty("block", "");
        entry.addProperty("count", found.left());
        entry.addProperty("at", found.dimension() + " " + found.first().toShortString().replace(",", ""));
        String waiting = LegacyMappings.waitingTarget(found.name(), found.meta(), found.source());
        if (waiting != null) entry.addProperty("becomesOnceInstalled", waiting);
        entry.addProperty("source", found.source());
        entry.addProperty("withItem", true);
        return entry;
    }

    /** one line per entry, so that a long list can be read and searched */
    private static void save(Path file, JsonObject root) throws IOException {
        StringBuilder text = new StringBuilder("{\n");
        int left = root.size();
        for (Map.Entry<String, JsonElement> member : root.entrySet()) {
            text.append("  ").append(GSON.toJson(member.getKey())).append(": ");
            if (member.getValue() instanceof JsonArray list) appendLines(text, list);
            else text.append(GSON.toJson(member.getValue()));
            text.append(--left > 0 ? ",\n" : "\n");
        }
        text.append("}\n");
        Files.createDirectories(file.getParent());
        Path written = file.resolveSibling(FILE + ".tmp");
        Files.writeString(written, text);
        Files.move(written, file, StandardCopyOption.REPLACE_EXISTING);
    }

    private static void appendLines(StringBuilder text, JsonArray list) {
        text.append("[");
        for (int i = 0; i < list.size(); ++i) {
            text.append(i == 0 ? "\n    " : ",\n    ");
            if (list.get(i) instanceof JsonObject entry) {
                String separator = "{";
                for (Map.Entry<String, JsonElement> member : entry.entrySet()) {
                    text.append(separator).append(GSON.toJson(member.getKey())).append(": ").append(GSON.toJson(member.getValue()));
                    separator = ", ";
                }
                text.append(entry.size() == 0 ? "{}" : "}");
            } else {
                text.append(GSON.toJson(list.get(i)));
            }
        }
        text.append("\n  ]");
    }
}
