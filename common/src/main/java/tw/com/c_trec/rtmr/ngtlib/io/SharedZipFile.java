package tw.com.c_trec.rtmr.ngtlib.io;

import jp.ngt.ngtlib.io.NGTFileLoader;

import java.io.File;
import java.io.IOException;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.zip.ZipFile;

/**
 * One {@link ZipFile} object per archive for archives read with a non-UTF-8 charset (MS932 packs).
 * <p>
 * JDK 17 shares a zip's central directory ({@code ZipFile$Source}, keyed by the file and "UTF-8 or not") between all
 * ZipFile objects open on it, together with the ZipCoder of the first one. A non-UTF-8 ZipCoder keeps a single
 * CharsetDecoder, which is not thread safe, while each ZipFile only synchronizes on itself. Two threads reading the same
 * MS932 pack through two ZipFile objects - the model pack load thread (FIXFileLoader) and ClientProxy#versionCheck
 * (NGTFileLoader) - could corrupt that decoder ("Current state = FLUSHED, new state = CODING_END"). With one shared
 * ZipFile object every entry name is decoded under that object's lock. What is read, and when, does not change; UTF-8
 * archives (a stateless ZipCoder) keep their own objects.
 */
public final class SharedZipFile extends ZipFile {
    private static final Map<String, SharedZipFile> OPEN = new HashMap<>();

    private final String key;
    private final long lastModified;
    private final long length;
    private int refs = 1;

    private SharedZipFile(File file, Charset charset, String key) throws IOException {
        super(file, charset);
        this.key = key;
        this.lastModified = file.lastModified();
        this.length = file.length();
    }

    /** a ZipFile for the archive; non-UTF-8: the one already open (if the file is unchanged), closed by its last user */
    public static ZipFile open(File file, Charset charset) throws IOException {
        if (charset.equals(StandardCharsets.UTF_8)) {
            return new ZipFile(file, charset);
        }
        String key = file.getCanonicalPath() + "|" + charset.name();
        synchronized (OPEN) {
            SharedZipFile z = OPEN.get(key);
            if (z != null && z.lastModified == file.lastModified() && z.length == file.length()) {
                ++z.refs;
                return z;
            }
            SharedZipFile created = new SharedZipFile(file, charset, key);
            if (z == null) {
                OPEN.put(key, created);
            } else {
                created.refs = 1; // the file changed: the JDK opens a new central directory as well; not shared
            }
            return created;
        }
    }

    @Override
    public void close() throws IOException {
        synchronized (OPEN) {
            if (this.refs <= 0) return;
            if (--this.refs > 0) return;
            if (OPEN.get(this.key) == this) {
                OPEN.remove(this.key);
            }
        }
        super.close();
    }
}
