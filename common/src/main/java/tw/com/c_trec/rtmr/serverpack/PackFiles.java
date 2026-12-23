package tw.com.c_trec.rtmr.serverpack;

import tw.com.c_trec.rtmr.compat.pack.PackFileNames;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.Enumeration;
import java.util.List;
import java.util.Locale;
import java.util.zip.ZipEntry;
import java.util.zip.ZipException;
import java.util.zip.ZipFile;

/**
 * Server packs: the files of one pack (a zip / jar or a folder) as the server hands them out, by path, sorted.
 * Archiver junk and unsafe names are left out.
 */
final class PackFiles {
    /** junk that archivers add */
    private static final List<String> SKIP = Arrays.asList("__macosx/", ".ds_store", "thumbs.db", "desktop.ini");
    /** 1.12-era packs from Japan often have file names in Shift_JIS */
    private static final Charset MS932 = Charset.forName("MS932");

    private PackFiles() {
    }

    /** one file: where its bytes come from */
    interface Source {
        byte[] read() throws IOException;
    }

    interface Visitor {
        void file(String path, Source source) throws IOException;
    }

    interface EntryVisitor {
        /** @param entry the name of the entry in the zip as it is stored there ({@link ZipFile#getEntry}) */
        void file(String path, String entry, Source source) throws IOException;
    }

    static boolean isPack(File f) {
        return f.isDirectory() || (f.isFile() && PackFileNames.hasArchiveExtension(f.getName()));
    }

    static boolean skip(String path) {
        String p = path.toLowerCase(Locale.ROOT);
        for (String s : SKIP) {
            if (p.startsWith(s) || p.endsWith("/" + s) || p.equals(s) || p.contains("/" + s)) {
                return true;
            }
        }
        return path.contains("..") || path.startsWith("/");
    }

    /** a zip opened with UTF-8 names, or Shift_JIS ones when they are not UTF-8 */
    static ZipFile openZip(File f) throws IOException {
        try {
            return new ZipFile(f, StandardCharsets.UTF_8);
        } catch (ZipException | IllegalArgumentException e) {
            return new ZipFile(f, MS932);
        }
    }

    /** every file of a folder pack, by path */
    static void forEachInDir(Path root, Visitor v) throws IOException {
        List<Path> list;
        try (var walk = Files.walk(root)) {
            list = walk.filter(Files::isRegularFile).sorted(Comparator.comparing(p -> rel(root, p))).toList();
        }
        for (Path p : list) {
            String path = rel(root, p);
            if (!skip(path)) {
                v.file(path, () -> Files.readAllBytes(p));
            }
        }
    }

    /** every file of a zip pack, by path, with its entry name (the sources read from {@code zip} while it is open) */
    static void forEachZipEntry(ZipFile zip, EntryVisitor v) throws IOException {
        List<ZipEntry> list = new ArrayList<>();
        for (Enumeration<? extends ZipEntry> en = zip.entries(); en.hasMoreElements(); ) {
            ZipEntry ze = en.nextElement();
            if (!ze.isDirectory() && !skip(ze.getName().replace('\\', '/'))) {
                list.add(ze);
            }
        }
        list.sort(Comparator.comparing(ze -> ze.getName().replace('\\', '/')));
        for (ZipEntry ze : list) {
            v.file(ze.getName().replace('\\', '/'), ze.getName(), () -> {
                try (InputStream in = zip.getInputStream(ze)) {
                    return in.readAllBytes();
                }
            });
        }
    }

    private static String rel(Path root, Path p) {
        return root.relativize(p).toString().replace('\\', '/');
    }
}
