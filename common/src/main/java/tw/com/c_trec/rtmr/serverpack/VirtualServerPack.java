package tw.com.c_trec.rtmr.serverpack;

import com.anatawa12.fixRtm.io.FIXModelPack;
import com.anatawa12.fixRtm.io.FIXResource;
import jp.ngt.ngtlib.io.FileMatcher;
import jp.ngt.ngtlib.io.ScanResult;
import jp.ngt.rtm.RTMCore;
import net.minecraft.resources.ResourceLocation;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Server packs, client side: a pack received from the server, as RTM's pack source. Its files are those of the cache
 * ({@link ServerPackCache}), read each time one is opened. Closed when the player leaves the server: it serves nothing
 * more then.
 */
public final class VirtualServerPack implements FIXModelPack {
    private final String name;
    private final File root;
    private final Map<String, Stored> files; // entry name -> data, in the pack's order
    private final Map<String, String> ignoreCase = new HashMap<>();
    /** first entry with each file name, like the scan of a zip pack resolved json files (NGTFileLoader#getStreamFromArchive) */
    private final Map<String, String> firstByFileName = new HashMap<>();
    private final Set<String> domains;
    private final String sha1Hash;
    private volatile boolean closed;

    /** one file: its info and where the cache keeps it */
    record Stored(SpMessage.FileInfo info, java.nio.file.Path file) {
    }

    VirtualServerPack(String name, Map<String, Stored> files) {
        this.name = name;
        this.root = new File(ServerPackRepository.folder().toFile(), name);
        this.files = Collections.unmodifiableMap(new LinkedHashMap<>(files));
        Set<String> domains = new LinkedHashSet<>();
        java.security.MessageDigest md = SpHash.sha256();
        for (Map.Entry<String, Stored> e : this.files.entrySet()) {
            String entry = e.getKey();
            String[] parts = entry.split("/");
            if (parts.length >= 2 && parts[0].equals("assets") && !parts[1].isEmpty()) {
                domains.add(parts[1]);
            }
            this.ignoreCase.put(entry.toLowerCase(Locale.ROOT), entry);
            this.firstByFileName.putIfAbsent(new File(entry).getName(), entry);
            md.update(entry.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            md.update(e.getValue().info.sha256());
        }
        this.domains = Collections.unmodifiableSet(domains);
        this.sha1Hash = SpHash.hex(md.digest()).substring(0, 40);
    }

    public String name() {
        return this.name;
    }

    /** the contents (cache names) this pack reads */
    java.util.Set<String> contentNames() {
        java.util.Set<String> out = new java.util.HashSet<>();
        for (Stored st : this.files.values()) {
            out.add(ServerPackCache.name(st.info()));
        }
        return out;
    }

    /** files of this pack that {@code other} does not have with the same content, or has and this one not */
    int filesDifferentFrom(VirtualServerPack other) {
        int n = 0;
        for (Map.Entry<String, Stored> e : this.files.entrySet()) {
            Stored o = other.files.get(e.getKey());
            if (o == null || !o.file().equals(e.getValue().file())) n++;
        }
        for (String k : other.files.keySet()) {
            if (!this.files.containsKey(k)) n++;
        }
        return n;
    }

    private volatile Boolean kpxCheck;

    /** whether a script of this pack checks for KaizPatchX (the pack manager offers the persona toggle then) */
    public boolean checksKaizPatchX() {
        Boolean b = this.kpxCheck;
        if (b == null) {
            boolean found = false;
            for (String entry : this.files.keySet()) {
                if (!entry.toLowerCase(Locale.ROOT).endsWith(".js")) continue;
                try (InputStream in = this.openEntry(entry)) {
                    if (in != null && tw.com.c_trec.rtmr.compat.script.KaizPatchXPacks.checks(in.readAllBytes())) {
                        found = true;
                        break;
                    }
                } catch (IOException ignored) {
                    // openEntry returns an in-memory stream (it logs its own read errors): reading it does not fail
                }
            }
            this.kpxCheck = b = found;
        }
        return b;
    }

    // ---- FIXModelPack

    @Override
    public String getSha1Hash() {
        return this.sha1Hash;
    }

    @Override
    public File getFile() {
        return this.root;
    }

    @Override
    public Set<String> getDomains() {
        return this.domains;
    }

    @Override
    public FIXResource getFile(ResourceLocation location) {
        String path = "assets/" + location.getNamespace() + "/" + location.getPath();
        path = this.ignoreCase.getOrDefault(path.toLowerCase(Locale.ROOT), path);
        InputStream in = this.openEntry(path);
        return in == null ? null : new FIXResource(this, in);
    }

    @Override
    public Collection<String> getEntryNames() {
        return this.files.keySet();
    }

    @Override
    public InputStream openEntry(String name) {
        Stored s = this.files.get(name);
        if (s == null || this.closed) {
            return null; // not in the pack, or the pack was unloaded (left the server)
        }
        try {
            return new ByteArrayInputStream(this.read(s));
        } catch (IOException e) {
            RTMCore.LOGGER.error("[RTM] Server packs: cannot open {} of {}: {}", name, this.name, e.toString());
            return null;
        }
    }

    @Override
    public void close() {
        this.closed = true;
    }

    @Override
    public long entryStamp(String name) {
        Stored s = this.files.get(name);
        return s == null ? -1L : ByteBuffer.wrap(s.info.sha256()).getLong() & Long.MAX_VALUE;
    }

    // ---- RTM's file scan (NGTFileLoader)

    /** adds the entries the matchers take, as {@link ServerPackFile}s */
    public void scan(ScanResult result, FileMatcher... matchers) {
        for (String entry : this.files.keySet()) {
            ServerPackFile f = new ServerPackFile(this, entry);
            for (FileMatcher m : matchers) {
                if (m.match(f)) {
                    result.add(this.name, m, f);
                }
            }
        }
    }

    /** the stream for a scanned file: as for a zip pack, the first entry of the pack with the same file name */
    public InputStream open(ServerPackFile file) throws IOException {
        String entry = this.firstByFileName.get(file.getName());
        InputStream in = entry == null ? null : this.openEntry(entry);
        if (in == null) {
            throw new FileNotFoundException("On get stream : " + file.getName());
        }
        return in;
    }

    // ----

    byte[] read(Stored s) throws IOException {
        if (this.closed) {
            throw new IOException("the pack was unloaded");
        }
        return ServerPackCache.read(s.file, s.info);
    }
}
