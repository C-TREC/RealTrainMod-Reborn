package tw.com.c_trec.rtmr.compat.pack;

import java.util.Locale;

/** File names of archive packs: a pack file is a {@code .zip} or {@code .jar}, extension case ignored. */
public final class PackFileNames {
    private PackFileNames() {
    }

    public static boolean hasArchiveExtension(String name) {
        String n = name.toLowerCase(Locale.ROOT);
        return n.endsWith(".zip") || n.endsWith(".jar");
    }

    /** {@code name} without its {@code .zip} / {@code .jar} extension, or unchanged when it has neither */
    public static String stripArchiveExtension(String name) {
        return hasArchiveExtension(name) ? name.substring(0, name.length() - 4) : name;
    }
}
