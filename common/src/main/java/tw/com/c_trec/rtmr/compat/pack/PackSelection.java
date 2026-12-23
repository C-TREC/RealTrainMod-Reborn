package tw.com.c_trec.rtmr.compat.pack;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import jp.ngt.rtm.RTMCore;
import dev.architectury.platform.Platform;

import java.io.File;
import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;

/**
 * the pack folder and the enabled packs of {@link PackLoadMode#RESOURCEPACKS}.
 * <p>
 * Folder: {@code <gameDir>/resourcepacks/rtm/}; a pack is a {@code .zip} / {@code .jar} file or a folder directly in it
 * (id = its file name). Created when the mode is switched on and at start-up in that mode.
 * <p>
 * {@code config/rtm_modelpacks.json}: {@code {"version":1,"enabled":["top.zip","next.zip",...]}} - the enabled packs, in
 * priority order like vanilla's "selected" resource pack list: the FIRST entry is the TOP of the list and has the
 * HIGHEST priority. When two enabled packs (or a pack and RTM's built-in content) define a model set with the same
 * name, or the same asset path, the higher one wins; built-in content is below every pack.
 * <ul>
 *   <li>A pack found in the folder that is not in the list is available but disabled (it does not load until enabled).</li>
 *   <li>Exception, first use: when rtm_modelpacks.json does not exist yet, the packs already in the folder are enabled
 *       (alphabetical order) and the file is written. The folder is normally empty at that point (it is created by the
 *       switch to the mode), so in practice every pack added later starts disabled.</li>
 *   <li>An enabled entry whose file is missing stays in the list (it loads again when the file comes back) but is not
 *       loaded; {@link #enabledFiles()} skips it.</li>
 * </ul>
 */
public final class PackSelection {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();

    private static List<String> enabled;

    private PackSelection() {
    }

    public static File packDir() {
        return Platform.getGameFolder().resolve("resourcepacks").resolve("rtm").toFile().getAbsoluteFile();
    }

    public static File configFile() {
        return Platform.getConfigFolder().resolve("rtm_modelpacks.json").toFile();
    }

    /** creates resourcepacks/rtm if missing */
    public static void ensureDir() {
        File dir = packDir();
        if (!dir.isDirectory() && !dir.mkdirs()) {
            RTMCore.LOGGER.error("[packmgr] could not create the pack folder {}", dir);
        }
    }

    public static boolean isPackFile(File f) {
        if (f.getName().startsWith(".")) return false;
        if (f.isDirectory()) return true;
        return f.isFile() && PackFileNames.hasArchiveExtension(f.getName());
    }

    /** pack ids (file names) in the folder, case-insensitive alphabetical; lists only, opens nothing */
    public static List<String> folderPacks() {
        File[] files = packDir().listFiles();
        List<String> list = new ArrayList<>();
        if (files != null) {
            for (File f : files) {
                if (isPackFile(f)) list.add(f.getName());
            }
        }
        list.sort(String.CASE_INSENSITIVE_ORDER);
        return list;
    }

    private static synchronized void ensureLoaded() {
        if (enabled != null) return;
        File file = configFile();
        List<String> list = new ArrayList<>();
        if (file.isFile()) {
            try (Reader r = Files.newBufferedReader(file.toPath(), StandardCharsets.UTF_8)) {
                JsonElement root = JsonParser.parseReader(r);
                if (root.isJsonObject() && root.getAsJsonObject().get("enabled") instanceof JsonArray arr) {
                    for (JsonElement e : arr) {
                        if (e.isJsonPrimitive()) list.add(e.getAsString());
                    }
                }
            } catch (IOException | RuntimeException e) {
                // a file players edit: wrong JSON types throw IllegalStateException / UnsupportedOperationException
                RTMCore.LOGGER.error("[packmgr] could not read {}; no pack is enabled", file, e);
            }
            enabled = dedupe(list);
        } else {
            // first use of the mode: whatever is already in the folder is enabled (see the class comment)
            enabled = dedupe(folderPacks());
            saveLocked();
        }
    }

    private static List<String> dedupe(List<String> list) {
        return new ArrayList<>(new LinkedHashSet<>(list));
    }

    /** enabled pack ids, highest priority first (including entries whose file is currently missing) */
    public static synchronized List<String> enabled() {
        ensureLoaded();
        return Collections.unmodifiableList(new ArrayList<>(enabled));
    }

    /** sets the enabled packs, highest priority first; not saved (see {@link #save()}) */
    public static synchronized void setEnabled(List<String> ids) {
        ensureLoaded();
        enabled = dedupe(ids);
    }

    public static synchronized void save() {
        ensureLoaded();
        saveLocked();
    }

    private static void saveLocked() {
        File file = configFile();
        JsonObject root = new JsonObject();
        root.addProperty("version", 1);
        JsonArray arr = new JsonArray();
        enabled.forEach(arr::add);
        root.add("enabled", arr);
        try {
            Files.createDirectories(file.toPath().getParent());
            File tmp = new File(file.getPath() + ".tmp");
            try (Writer w = Files.newBufferedWriter(tmp.toPath(), StandardCharsets.UTF_8)) {
                GSON.toJson(root, w);
            }
            Files.move(tmp.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            RTMCore.LOGGER.error("[packmgr] could not write {}", file, e);
        }
    }

    /** forgets the in-memory list so that the next access reads the file again */
    public static synchronized void reloadFromDisk() {
        enabled = null;
    }

    /** the enabled pack files that exist, highest priority first */
    public static List<File> enabledFiles() {
        File dir = packDir();
        List<File> files = new ArrayList<>();
        for (String id : enabled()) {
            // only names directly in the folder
            if (id.isEmpty() || id.contains("/") || id.contains("\\") || id.equals("..") || id.equals(".")) continue;
            File f = new File(dir, id);
            if (isPackFile(f)) files.add(f);
        }
        return files;
    }
}
