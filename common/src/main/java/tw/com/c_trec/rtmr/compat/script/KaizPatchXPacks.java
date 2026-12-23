package tw.com.c_trec.rtmr.compat.script;

import tw.com.c_trec.rtmr.compat.pack.PackFileNames;
import tw.com.c_trec.rtmr.compat.pack.RtmPackManager;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * The installed packs whose scripts check for KaizPatchX (a string literal containing "KaizPatch", as in
 * {@code RTMCore.VERSION.indexOf("KaizPatch")}): only those are offered for the KaizPatchX persona (PackPersona) on the
 * screens, so the list stays short. Read once per pack file (cached by path, size and time).
 */
public final class KaizPatchXPacks {
    private KaizPatchXPacks() {
    }

    private static final Pattern CHECK = Pattern.compile("[\"'][^\"'\\r\\n]*KaizPatch[^\"'\\r\\n]*[\"']");

    private record Cached(long size, long modified, boolean check) {
    }

    private static final Map<String, Cached> CACHE = new ConcurrentHashMap<>();

    /** a pack shown on the screens: file name (the rtm.cfg identifier), display name */
    public record Entry(String fileName, String displayName) {
    }

    /** installed packs (pack manager list, every load mode) with a KaizPatchX check, in list order */
    public static List<Entry> withChecks() {
        List<Entry> out = new ArrayList<>();
        for (RtmPackManager.PackInfo p : RtmPackManager.listPacks()) {
            if (p.builtin() || p.file() == null || !p.present()) continue;
            if (hasCheck(p.file())) out.add(new Entry(p.file().getName(), p.displayName()));
        }
        return out;
    }

    public static boolean hasCheck(File file) {
        if (file == null) return false;
        long size = file.isFile() ? file.length() : 0L, modified = file.lastModified();
        Cached c = CACHE.get(file.getAbsolutePath());
        if (c != null && c.size == size && c.modified == modified) return c.check;
        boolean found = scan(file);
        CACHE.put(file.getAbsolutePath(), new Cached(size, modified, found));
        return found;
    }

    private static boolean scan(File file) {
        try {
            if (file.isDirectory()) {
                try (Stream<java.nio.file.Path> s = Files.walk(file.toPath())) {
                    return s.filter(p -> p.toString().toLowerCase(java.util.Locale.ROOT).endsWith(".js")).anyMatch(p -> {
                        try {
                            return check(Files.readAllBytes(p));
                        } catch (IOException e) {
                            return false;
                        }
                    });
                }
            }
            if (!PackFileNames.hasArchiveExtension(file.getName())) return false;
            try {
                return scanZip(file, StandardCharsets.UTF_8);
            } catch (IllegalArgumentException e) {
                return scanZip(file, Charset.forName("MS932")); // entry names not in UTF-8 (Japanese packs)
            }
        } catch (IOException e) {
            return false;
        }
    }

    private static boolean scanZip(File file, Charset cs) throws IOException {
        try (ZipFile z = new ZipFile(file, cs)) {
            Enumeration<? extends ZipEntry> en = z.entries();
            while (en.hasMoreElements()) {
                ZipEntry e = en.nextElement();
                if (e.isDirectory() || !e.getName().toLowerCase(java.util.Locale.ROOT).endsWith(".js")) continue;
                try (InputStream in = z.getInputStream(e)) {
                    if (check(in.readAllBytes())) return true;
                }
            }
        }
        return false;
    }

    /** whether this script checks for KaizPatchX (server packs: their scripts one by one) */
    public static boolean checks(byte[] js) {
        return check(js);
    }

    private static boolean check(byte[] js) {
        // ASCII search first ("KaizPatch" is ASCII in every encoding the packs use), then the literal check
        String s = new String(js, StandardCharsets.ISO_8859_1);
        return s.contains("KaizPatch") && CHECK.matcher(s).find();
    }
}
