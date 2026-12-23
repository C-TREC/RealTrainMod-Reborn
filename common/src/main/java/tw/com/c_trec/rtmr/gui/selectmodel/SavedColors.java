package tw.com.c_trec.rtmr.gui.selectmodel;

import dev.architectury.platform.Platform;
import jp.ngt.rtm.RTMCore;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Model screen: the colour panel's favourite and recent colours, kept in config/rtmr_colors.txt on the
 * player's computer for every world and server. Lines {@code favorites=0xRRGGBB,...} and {@code recent=...}. A file
 * that cannot be read or written is reported in the panel; colours are then not saved for the rest of the session, so
 * a file that could not be read is never overwritten.
 */
@Environment(EnvType.CLIENT)
public final class SavedColors {
    public static final int MAX_FAVORITES = 16, MAX_RECENT = 8;
    /** white, black, red, yellow, green, blue */
    private static final int[] DEFAULT_FAVORITES = {0xFFFFFF, 0x000000, 0xE53935, 0xFDD835, 0x43A047, 0x1E88E5};
    private static final String FILE = "rtmr_colors.txt";

    private static SavedColors instance;

    public final List<Integer> favorites = new ArrayList<>();
    public final List<Integer> recent = new ArrayList<>();
    /** why the colours are not saved (null: they are) */
    private String problem;

    private SavedColors() {
    }

    public static SavedColors get() {
        if (instance == null) {
            instance = new SavedColors();
            instance.load(file());
        }
        return instance;
    }

    static Path file() {
        return Platform.getConfigFolder().resolve(FILE);
    }

    public String problem() {
        return this.problem;
    }

    private void load(Path path) {
        for (int c : DEFAULT_FAVORITES) this.favorites.add(c);
        if (!Files.exists(path)) return;
        List<Integer> fav = new ArrayList<>(), rec = new ArrayList<>();
        try {
            for (String line : Files.readAllLines(path, StandardCharsets.UTF_8)) {
                line = line.trim();
                if (line.isEmpty() || line.startsWith("#")) continue;
                int eq = line.indexOf('=');
                String name = eq < 0 ? line : line.substring(0, eq).trim();
                List<Integer> into = name.equals("favorites") ? fav : name.equals("recent") ? rec : null;
                if (into == null) throw new IOException("unknown line: " + line);
                for (String t : line.substring(eq + 1).split(",")) {
                    if (!t.isBlank()) into.add(parse(t.trim()));
                }
            }
        } catch (IOException | NumberFormatException e) {
            RTMCore.LOGGER.error("[model screen] cannot read the saved colours {}; they are not saved this session", path, e);
            this.problem = path + ": " + e.getMessage();
            return;
        }
        this.favorites.clear();
        fav.stream().distinct().limit(MAX_FAVORITES).forEach(this.favorites::add);
        rec.stream().distinct().limit(MAX_RECENT).forEach(this.recent::add);
    }

    private static int parse(String t) {
        int v = Integer.decode(t);
        if (v < 0 || v > 0xFFFFFF) throw new NumberFormatException("not a colour: " + t);
        return v;
    }

    public void save() {
        if (this.problem != null) return;
        Path path = file();
        String text = "# RTM model screen colours (0xRRGGBB), shared by every world and server\n"
                + "favorites=" + join(this.favorites) + "\n"
                + "recent=" + join(this.recent) + "\n";
        try {
            Files.createDirectories(path.getParent());
            Files.writeString(path, text, StandardCharsets.UTF_8);
        } catch (IOException e) {
            RTMCore.LOGGER.error("[model screen] cannot save the colours to {}", path, e);
            this.problem = path + ": " + e.getMessage();
        }
    }

    private static String join(List<Integer> colors) {
        StringBuilder sb = new StringBuilder();
        for (int c : colors) {
            if (sb.length() > 0) sb.append(',');
            sb.append(hex(c));
        }
        return sb.toString();
    }

    public static String hex(int c) {
        return String.format(Locale.ROOT, "0x%06X", c & 0xFFFFFF);
    }

    /** a colour used on done: to the front, at most {@link #MAX_RECENT} */
    public void used(int c) {
        this.recent.remove((Integer) c);
        this.recent.add(0, c);
        while (this.recent.size() > MAX_RECENT) this.recent.remove(this.recent.size() - 1);
        this.save();
    }
}
