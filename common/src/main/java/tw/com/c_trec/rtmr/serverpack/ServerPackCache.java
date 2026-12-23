package tw.com.c_trec.rtmr.serverpack;

import jp.ngt.rtm.RTMCore;

import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.security.MessageDigest;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;

/**
 * Server packs, client side: the received files in {@code <game>/rtm_server_pack_files/}, one folder per server address
 * (its name a hash of the address). Every file is kept exactly as it is in the server's pack, named by the SHA-256 of
 * its bytes in hex, so files with the same content are kept once and a later join downloads only what it lacks.
 * {@code <hex>.part} holds a file still being received, in the form it is sent (stored or deflated); a download that
 * broke off goes on from its last whole chunk. A complete file is checked against its hash before it gets its name.
 */
public final class ServerPackCache {
    public static final String FOLDER = "rtm_server_pack_files";
    private static final String PART = ".part";
    private static final String TMP = ".tmp";

    private ServerPackCache() {
    }

    public static Path root() {
        return dev.architectury.platform.Platform.getGameFolder().resolve(FOLDER);
    }

    /** the folder of the server at {@code address} ("host:port", lower case) */
    public static Path dir(String address) {
        return root().resolve(SpHash.hex(SpHash.sha256(address.getBytes(StandardCharsets.UTF_8))).substring(0, 32));
    }

    /** the name of a file's content in the cache */
    static String name(SpMessage.FileInfo f) {
        return SpHash.hex(f.sha256());
    }

    /** the files of a cache folder (name -> size), from one listing (no file is opened) */
    record Folder(Map<String, Long> sizes) {
        static Folder read(Path dir) {
            Map<String, Long> sizes = new HashMap<>();
            if (!Files.isDirectory(dir)) return new Folder(sizes);
            try {
                // walkFileTree takes the sizes from the directory listing itself
                Files.walkFileTree(dir, java.util.EnumSet.noneOf(java.nio.file.FileVisitOption.class), 1, new java.nio.file.SimpleFileVisitor<>() {
                    @Override
                    public java.nio.file.FileVisitResult visitFile(Path file, java.nio.file.attribute.BasicFileAttributes attrs) {
                        if (attrs.isRegularFile()) sizes.put(file.getFileName().toString(), attrs.size());
                        return java.nio.file.FileVisitResult.CONTINUE;
                    }
                });
            } catch (IOException e) {
                RTMCore.LOGGER.warn("[RTM] Server packs: cannot list {}; everything is downloaded again", dir, e);
                sizes.clear();
            }
            return new Folder(sizes);
        }
    }

    /** what the cache has of a file: complete, or the whole chunks of its .part to go on from */
    record Resume(int from, boolean complete) {
    }

    static Resume resumeFrom(Path dir, SpMessage.FileInfo f, Folder folder) {
        String name = name(f);
        Long size = folder.sizes().get(name);
        if (size != null && size == f.rawSize()) {
            return new Resume(0, true);
        }
        Long part = folder.sizes().get(name + PART);
        if (part == null) {
            return new Resume(0, false);
        }
        // the last chunk is always asked for again: the file is finished when it arrives
        int count = SpMessage.chunkCount(f.wireSize());
        return new Resume((int) Math.min(part / SpMessage.CHUNK_BYTES, count - 1), false);
    }

    /** a file being received: chunks appended in order to its .part; {@link #finish} checks it and gives it its name */
    static final class Writer implements AutoCloseable {
        final Path dir;
        final SpMessage.FileInfo info;
        final int count;
        int next;
        private FileChannel ch;

        Writer(Path dir, SpMessage.FileInfo info, int from) {
            this.dir = dir;
            this.info = info;
            this.count = SpMessage.chunkCount(info.wireSize());
            this.next = from;
        }

        /**
         * the .part is opened when the file's data starts (not for every wanted file at once when the download begins:
         * tens of thousands of files cost seconds before the first byte), cut to the whole chunks it goes on from
         */
        private FileChannel channel() throws IOException {
            if (this.ch == null) {
                Files.createDirectories(this.dir);
                this.ch = FileChannel.open(this.dir.resolve(name(this.info) + PART), StandardOpenOption.CREATE, StandardOpenOption.WRITE);
                this.ch.truncate((long) this.next * SpMessage.CHUNK_BYTES);
                this.ch.position(this.ch.size());
            }
            return this.ch;
        }

        /** @return true when this was the last chunk */
        boolean append(byte[] data) throws IOException {
            long expected = Math.max(0, Math.min(SpMessage.CHUNK_BYTES, this.info.wireSize() - (long) this.next * SpMessage.CHUNK_BYTES));
            if (data.length != expected) {
                throw new IOException("chunk " + this.next + " of " + this.info.path() + " has " + data.length + " bytes, not " + expected);
            }
            ByteBuffer b = ByteBuffer.wrap(data);
            FileChannel c = this.channel();
            while (b.hasRemaining()) {
                c.write(b);
            }
            return ++this.next >= this.count;
        }

        /** the whole file is here: written to the disk, checked against its hash and named by it */
        void finish() throws IOException {
            this.channel().force(false);
            this.ch.close();
            this.ch = null;
            store(this.dir, this.info);
        }

        @Override
        public void close() {
            if (this.ch != null) {
                try {
                    this.ch.close();
                } catch (IOException e) {
                    RTMCore.LOGGER.warn("[RTM] Server packs: cannot close {}{}", name(this.info), PART, e);
                }
                this.ch = null;
            }
        }
    }

    /** the complete .part of {@code f}: inflated when sent deflated, checked against its hash, then {@code <hex>} */
    static void store(Path dir, SpMessage.FileInfo f) throws IOException {
        String name = name(f);
        Path part = dir.resolve(name + PART);
        Path file = dir.resolve(name);
        if (f.method() == 0) {
            if (Files.size(part) != f.rawSize() || !Arrays.equals(sha256(part), f.sha256())) {
                deleteQuietly(part);
                throw new IOException(f.path() + " does not match its hash");
            }
            Files.move(part, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            return;
        }
        byte[] raw = ServerPackRepository.inflate(Files.readAllBytes(part), (int) f.rawSize());
        if (!Arrays.equals(SpHash.sha256(raw), f.sha256())) {
            deleteQuietly(part);
            throw new IOException(f.path() + " does not match its hash");
        }
        Path tmp = dir.resolve(name + TMP);
        try (FileChannel c = FileChannel.open(tmp, StandardOpenOption.CREATE, StandardOpenOption.WRITE, StandardOpenOption.TRUNCATE_EXISTING)) {
            ByteBuffer b = ByteBuffer.wrap(raw);
            while (b.hasRemaining()) {
                c.write(b);
            }
            c.force(false);
        }
        Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        Files.delete(part);
    }

    private static byte[] sha256(Path file) throws IOException {
        MessageDigest md = SpHash.sha256();
        byte[] buf = new byte[64 * 1024];
        try (InputStream in = Files.newInputStream(file)) {
            for (int n; (n = in.read(buf)) > 0; ) {
                md.update(buf, 0, n);
            }
        }
        return md.digest();
    }

    /** the bytes of a cached file */
    static byte[] read(Path file, SpMessage.FileInfo f) throws IOException {
        byte[] all = Files.readAllBytes(file);
        if (all.length != f.rawSize()) {
            throw new IOException("cached file " + file.getFileName() + " has " + all.length + " bytes, not " + f.rawSize());
        }
        return all;
    }

    /** removes every file of {@code dir} (whole, .part or .tmp) whose content is not one of {@code keep} (hex names) */
    static void removeOthers(Path dir, Set<String> keep) {
        if (!Files.isDirectory(dir)) return;
        try (var list = Files.list(dir)) {
            for (Path p : (Iterable<Path>) list::iterator) {
                String n = p.getFileName().toString();
                String base = n.endsWith(PART) ? n.substring(0, n.length() - PART.length()) : n.endsWith(TMP) ? n.substring(0, n.length() - TMP.length()) : n;
                if (isContentName(base) && !keep.contains(base)) {
                    deleteQuietly(p);
                }
            }
        } catch (IOException e) {
            RTMCore.LOGGER.warn("[RTM] Server packs: cannot clean up {}", dir, e);
        }
    }

    /** the name of a content: 64 hex digits */
    private static boolean isContentName(String n) {
        if (n.length() != 64) return false;
        for (int i = 0; i < n.length(); i++) {
            if (Character.digit(n.charAt(i), 16) < 0) return false;
        }
        return true;
    }

    static void deleteDir(Path dir) {
        if (!Files.exists(dir)) return;
        try (var walk = Files.walk(dir)) {
            walk.sorted(java.util.Comparator.reverseOrder()).forEach(ServerPackCache::deleteQuietly);
        } catch (IOException e) {
            RTMCore.LOGGER.warn("[RTM] Server packs: cannot delete {}", dir, e);
        }
    }

    static void deleteQuietly(Path p) {
        try {
            Files.deleteIfExists(p);
        } catch (IOException e) {
            RTMCore.LOGGER.warn("[RTM] Server packs: cannot delete {}", p, e);
        }
    }
}
