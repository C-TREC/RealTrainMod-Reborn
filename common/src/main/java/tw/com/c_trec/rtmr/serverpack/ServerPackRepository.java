package tw.com.c_trec.rtmr.serverpack;

import jp.ngt.rtm.RTMCore;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.zip.Deflater;
import java.util.zip.ZipFile;

/**
 * Server packs: the packs a server hands out, from {@code rtm_server_packs/} of the game directory (zip files and
 * folders, one pack each). Scanned in the background at server start, and again by {@code /rtm serverpack reload}
 * (zip packs whose size and time are unchanged are not read again): every file ({@link PackFiles}) gets an id, its
 * size, the SHA-256 of its bytes and the form it is sent in (text-like files deflated when that saves at least a
 * tenth). The bytes themselves are read again when a player asks for them; a zip is open only while that happens (and
 * {@link ZipPool#IDLE_NANOS} after), so the server owner can replace or delete packs while the server runs (Windows
 * refuses that for an open file). Players get every file exactly as it is in the pack.
 */
public final class ServerPackRepository {
    public static final String FOLDER = "rtm_server_packs";
    /** files whose names end so are compressed for sending (the rest are compressed already, or rarely worth it) */
    private static final List<String> TEXT = Arrays.asList(".json", ".js", ".mqo", ".obj", ".mtl", ".txt", ".lang", ".cfg",
            ".properties", ".groovy", ".class", ".csv", ".tsv", ".xml", ".mcmeta", ".html", ".bbmodel", ".fsh", ".vsh", ".glsl", ".tcn");

    static final class Entry {
        final SpMessage.FileInfo info;
        final PackFiles.Source source;
        /** the bytes as sent, kept while memory allows (players download the same files) */
        java.lang.ref.SoftReference<byte[]> wire;

        Entry(SpMessage.FileInfo info, PackFiles.Source source) {
            this.info = info;
            this.source = source;
        }
    }

    private final List<SpMessage.PackInfo> packs;
    private final Entry[] byId;
    private final ZipPool zips;
    /** what the scan found per zip pack, for the next scan (unchanged zips are not read again) */
    private final Map<String, PackScan> zipScans;

    private ServerPackRepository(List<SpMessage.PackInfo> packs, Entry[] byId, ZipPool zips, Map<String, PackScan> zipScans) {
        this.packs = packs;
        this.byId = byId;
        this.zips = zips;
        this.zipScans = zipScans;
    }

    /** zips no one read for a while are closed (sender thread, often) */
    void closeIdleZips(long now) {
        this.zips.closeIdle(now);
    }

    public static Path folder() {
        return dev.architectury.platform.Platform.getGameFolder().resolve(FOLDER);
    }

    public static boolean isEmpty(ServerPackRepository repo) {
        return repo == null || repo.packs.isEmpty();
    }

    public List<SpMessage.PackInfo> packs() {
        return this.packs;
    }

    public long wireBytes() {
        long n = 0;
        for (SpMessage.PackInfo p : this.packs) {
            n += p.wireBytes();
        }
        return n;
    }

    Entry entry(int id) {
        return id >= 0 && id < this.byId.length ? this.byId[id] : null;
    }

    /** the number of files handed out (ids 0 .. fileCount - 1) */
    int fileCount() {
        return this.byId.length;
    }

    /** the bytes of a file as sent (deflated if its info says so) */
    byte[] wireBytes(Entry e) throws IOException {
        java.lang.ref.SoftReference<byte[]> ref = e.wire;
        byte[] w = ref != null ? ref.get() : null;
        if (w == null) {
            byte[] raw = e.source.read();
            if (!java.util.Arrays.equals(SpHash.sha256(raw), e.info.sha256())) {
                throw new IOException(e.info.path() + " changed since the server packs were scanned (/rtm serverpack reload)");
            }
            w = e.info.method() == 1 ? deflate(raw) : raw;
            if (w.length != e.info.wireSize()) {
                throw new IOException(e.info.path() + ": " + w.length + " bytes to send, " + e.info.wireSize() + " announced");
            }
            e.wire = new java.lang.ref.SoftReference<>(w);
        }
        return w;
    }

    public void close() {
        this.zips.closeAll();
    }

    /**
     * The zip packs of one repository: a zip is opened when a file of it is read and closed again once no one has read
     * it for {@link #IDLE_NANOS}.
     */
    static final class ZipPool {
        private static volatile long IDLE_NANOS = 20_000_000_000L;

        private static final class Open {
            final ZipFile zip;
            int readers;
            long lastUse;

            Open(ZipFile zip) {
                this.zip = zip;
            }
        }

        private final Map<File, Open> open = new java.util.HashMap<>();
        private boolean closed;

        byte[] read(File file, String entry) throws IOException {
            Open o;
            synchronized (this) {
                if (this.closed) throw new IOException("server packs closed");
                o = this.open.get(file);
                if (o == null) {
                    o = new Open(PackFiles.openZip(file));
                    this.open.put(file, o);
                }
                o.readers++;
            }
            try {
                java.util.zip.ZipEntry ze = o.zip.getEntry(entry);
                if (ze == null) {
                    throw new IOException(entry + " is no longer in " + file.getName() + " (/rtm serverpack reload)");
                }
                try (java.io.InputStream in = o.zip.getInputStream(ze)) {
                    return in.readAllBytes();
                }
            } finally {
                synchronized (this) {
                    o.readers--;
                    o.lastUse = System.nanoTime();
                }
            }
        }

        synchronized void closeIdle(long now) {
            for (var it = this.open.values().iterator(); it.hasNext(); ) {
                Open o = it.next();
                if (o.readers == 0 && now - o.lastUse > IDLE_NANOS) {
                    it.remove();
                    closeQuietly(o.zip);
                }
            }
        }

        synchronized void closeAll() {
            this.closed = true;
            for (Open o : this.open.values()) {
                closeQuietly(o.zip);
            }
            this.open.clear();
        }

        private static void closeQuietly(ZipFile z) {
            try {
                z.close();
            } catch (IOException ignored) {
                // a zip only read from: a failed close loses nothing
            }
        }
    }

    // ---- what changed between two scans

    /**
     * @param packsAdded / packsRemoved names; @param filesChanged files new or with other content in a pack that stayed;
     * @param filesRemoved files gone from a pack that stayed; @param bytesToSend what the new and changed files weigh
     */
    public record Diff(List<String> packsAdded, List<String> packsRemoved, int filesChanged, int filesRemoved, long bytesToSend,
                       boolean otherwise) {
        public boolean none() {
            return this.packsAdded.isEmpty() && this.packsRemoved.isEmpty() && this.filesChanged == 0 && this.filesRemoved == 0 && !this.otherwise;
        }
    }

    /** what a client of {@code before} has to get for {@code after} ({@code before} null: an empty one) */
    public static Diff diff(ServerPackRepository before, ServerPackRepository after) {
        Map<String, SpMessage.PackInfo> old = new java.util.LinkedHashMap<>();
        if (before != null) {
            for (SpMessage.PackInfo p : before.packs) old.put(p.name(), p);
        }
        List<String> added = new ArrayList<>(), removed = new ArrayList<>();
        int changed = 0, gone = 0;
        long bytes = 0;
        boolean otherwise = false;
        List<String> order = new ArrayList<>();
        for (SpMessage.PackInfo p : after.packs) {
            order.add(p.name());
            SpMessage.PackInfo o = old.remove(p.name());
            if (o == null) {
                added.add(p.name());
                bytes += p.wireBytes();
                continue;
            }
            if (!o.docName().equals(p.docName()) || !o.doc().equals(p.doc())) {
                otherwise = true;
            }
            Map<String, SpMessage.FileInfo> was = new java.util.HashMap<>();
            for (SpMessage.FileInfo f : o.files()) was.put(f.path(), f);
            for (SpMessage.FileInfo f : p.files()) {
                SpMessage.FileInfo w = was.remove(f.path());
                if (w == null || !w.equalsContent(f)) {
                    changed++;
                    bytes += f.wireSize();
                }
            }
            gone += was.size();
        }
        removed.addAll(old.keySet());
        return new Diff(added, removed, changed, gone, bytes, otherwise);
    }

    // ---- scanning

    /** a file found while scanning, before ids are given; {@code entry}: its name in the zip, null in a folder pack */
    private record Found(String path, String entry, byte[] sha256, long rawSize, long wireSize, byte method) {
    }

    private record FoundPack(String name, File item, List<Found> files, PackDocs.Doc doc) {
    }

    /** what one scan read of a zip pack: used again while the zip has the same size and time */
    private record PackScan(long length, long modified, List<Found> files, PackDocs.Doc doc) {
    }

    public static ServerPackRepository scan(Path folder) {
        return scan(folder, null);
    }

    /** @param previous the repository served so far: its zip packs that did not change are not read again (null: none) */
    public static ServerPackRepository scan(Path folder, ServerPackRepository previous) {
        ZipPool zips = new ZipPool();
        Map<String, PackScan> zipScans = new java.util.HashMap<>();
        File[] items = folder.toFile().listFiles();
        if (items == null) {
            return new ServerPackRepository(Collections.emptyList(), new Entry[0], zips, zipScans);
        }
        Arrays.sort(items, Comparator.comparing(File::getName));
        // 1. every pack: its files and hashes
        List<FoundPack> found = new ArrayList<>();
        for (File item : items) {
            if (!PackFiles.isPack(item) || ServerPackService.isDisabled(item.getName())) {
                continue;
            }
            String name = item.getName();
            PackScan before = item.isDirectory() || previous == null ? null : previous.zipScans.get(name);
            PackScan read;
            try {
                read = before != null && before.length == item.length() && before.modified == item.lastModified() ? before : read(item);
            } catch (IOException | RuntimeException e) {
                RTMCore.LOGGER.error("[RTM] Server packs: cannot read {}, left out", item, e);
                continue;
            }
            if (!item.isDirectory()) {
                zipScans.put(name, read);
            }
            if (!read.files.isEmpty()) {
                found.add(new FoundPack(name, item, read.files, read.doc));
            }
        }
        // 2. ids for the files handed out
        List<SpMessage.PackInfo> packs = new ArrayList<>();
        List<Entry> entries = new ArrayList<>();
        for (FoundPack fp : found) {
            List<SpMessage.FileInfo> files = new ArrayList<>();
            for (Found f : fp.files) {
                SpMessage.FileInfo info = new SpMessage.FileInfo(entries.size(), f.path, f.rawSize, f.wireSize, f.method, f.sha256);
                PackFiles.Source source;
                if (f.entry == null) {
                    Path file = fp.item.toPath().resolve(f.path);
                    source = () -> Files.readAllBytes(file);
                } else {
                    File zip = fp.item;
                    String entry = f.entry;
                    source = () -> zips.read(zip, entry);
                }
                entries.add(new Entry(info, source));
                files.add(info);
            }
            packs.add(new SpMessage.PackInfo(fp.name, Collections.unmodifiableList(files), fp.doc.name(), fp.doc.text()));
        }
        return new ServerPackRepository(Collections.unmodifiableList(packs), entries.toArray(new Entry[0]), zips, zipScans);
    }

    /** the files of a pack with their hashes, and its document */
    private static PackScan read(File item) throws IOException {
        long length = item.length(), modified = item.lastModified();
        List<Found> files = new ArrayList<>();
        Map<String, byte[]> docFiles = new java.util.HashMap<>();
        PackFiles.EntryVisitor v = (path, entry, src) -> {
            byte[] raw = src.read();
            if (PackDocs.candidate(path, raw.length)) {
                docFiles.put(path, raw);
            }
            files.add(found(path, entry, raw));
        };
        if (item.isDirectory()) {
            PackFiles.forEachInDir(item.toPath(), (path, src) -> v.file(path, null, src));
        } else {
            try (ZipFile zip = PackFiles.openZip(item)) {
                PackFiles.forEachZipEntry(zip, v);
            }
        }
        return new PackScan(length, modified, List.copyOf(files), PackDocs.pick(paths(files), docFiles));
    }

    /** a file as it is sent: text-like files deflated when that saves at least a tenth */
    private static Found found(String path, String entry, byte[] raw) {
        byte method = 0;
        long wire = raw.length;
        if (compressible(path) && raw.length >= 256) {
            int n = deflate(raw).length;
            if (n <= raw.length * 9L / 10) {
                method = 1;
                wire = n;
            }
        }
        return new Found(path, entry, SpHash.sha256(raw), raw.length, wire, method);
    }

    private static List<String> paths(List<Found> files) {
        List<String> out = new ArrayList<>(files.size());
        for (Found f : files) {
            out.add(f.path);
        }
        return out;
    }

    static boolean compressible(String path) {
        String p = path.toLowerCase(Locale.ROOT);
        for (String s : TEXT) {
            if (p.endsWith(s)) {
                return true;
            }
        }
        return false;
    }

    static byte[] deflate(byte[] raw) {
        Deflater d = new Deflater(Deflater.BEST_SPEED);
        try {
            d.setInput(raw);
            d.finish();
            ByteArrayOutputStream out = new ByteArrayOutputStream(Math.max(64, raw.length / 3));
            byte[] buf = new byte[64 * 1024];
            while (!d.finished()) {
                int n = d.deflate(buf);
                out.write(buf, 0, n);
            }
            return out.toByteArray();
        } finally {
            d.end();
        }
    }

    static byte[] inflate(byte[] wire, int rawSize) throws IOException {
        java.util.zip.Inflater inf = new java.util.zip.Inflater();
        try {
            inf.setInput(wire);
            byte[] out = new byte[rawSize];
            int pos = 0;
            while (pos < rawSize && !inf.finished()) {
                int n = inf.inflate(out, pos, rawSize - pos);
                if (n == 0 && (inf.needsInput() || inf.needsDictionary())) {
                    break;
                }
                pos += n;
            }
            if (pos != rawSize || !inf.finished()) {
                throw new IOException("inflated " + pos + " of " + rawSize + " bytes");
            }
            return out;
        } catch (java.util.zip.DataFormatException e) {
            throw new IOException(e);
        } finally {
            inf.end();
        }
    }
}
