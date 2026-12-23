package tw.com.c_trec.rtmr.serverpack;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/**
 * Server packs: the messages of {@link PacketServerPack#MESSAGE}. One type byte, then the fields in a fixed order
 * (DataOutput). Decoding checks every count and size, since a message is only trusted to come from the peer, not to be
 * well formed.
 */
public final class SpMessage {
    /** C->S: the client takes the offer (first message, no fields) */
    public static final byte FINISHED = 1;
    /** S->C: the packs and their files */
    public static final byte MANIFEST = 2;
    /** C->S: the files the client needs (file id, first chunk wanted) */
    public static final byte REQUEST = 3;
    /** S->C: a piece of a file */
    public static final byte CHUNK = 4;
    /** C->S: a chunk arrived (its sequence number) */
    public static final byte ACK = 5;
    /** S->C: waiting for a download slot (position in the queue, 1 = next) */
    public static final byte QUEUED = 6;
    /** both: something went wrong, the download ends */
    public static final byte ERROR = 7;
    /** C->S: the client does not want (more of) the files */
    public static final byte CANCEL = 8;
    /** C->S: the player accepted the packs and terms (the hash of what was shown) */
    public static final byte ACCEPT = 11;

    static final int MAX_PACKS = 4096;
    static final int MAX_FILES = 1 << 20;
    static final int MAX_CHUNK = 1024 * 1024;
    /** bytes of a file (as sent) per chunk */
    public static final int CHUNK_BYTES = 128 * 1024;
    /** budget of one manifest part (a packet must stay under Minecraft's 1 MiB server payload limit) */
    private static int MANIFEST_PART_BYTES = 512 * 1024;
    /** most wanted files in one request part (8 bytes each; a client payload must stay under 32 KiB) */
    static final int MAX_REQUEST_PART = 3000;
    /** wanted files per request part the client sends */
    private static int REQUEST_PART = MAX_REQUEST_PART;

    private SpMessage() {
    }

    /** the chunks of a file of {@code wireSize} bytes as sent (an empty file is one empty chunk) */
    public static int chunkCount(long wireSize) {
        return wireSize == 0 ? 1 : (int) ((wireSize + CHUNK_BYTES - 1) / CHUNK_BYTES);
    }

    // ---- model

    /** a file of a pack as sent: {@code method} 0 = stored, 1 = deflate; the hash is of the original bytes */
    public record FileInfo(int id, String path, long rawSize, long wireSize, byte method, byte[] sha256) {
        /** same sizes, form and hash (the id and path aside) */
        public boolean equalsContent(FileInfo o) {
            return this.rawSize == o.rawSize && this.wireSize == o.wireSize && this.method == o.method && java.util.Arrays.equals(this.sha256, o.sha256);
        }
    }

    /**
     * @param docName path of the pack's document shown to the players before they agree ({@link PackDocs}), "" = none
     * @param doc     its text
     */
    public record PackInfo(String name, List<FileInfo> files, String docName, String doc) {
        public PackInfo(String name, List<FileInfo> files) {
            this(name, files, "", "");
        }

        /** the same pack with other files (a segment of it) */
        PackInfo withFiles(List<FileInfo> files) {
            return new PackInfo(this.name, files, this.docName, this.doc);
        }

        public long wireBytes() {
            long n = 0;
            for (FileInfo f : this.files) {
                n += f.wireSize;
            }
            return n;
        }
    }

    /**
     * @param terms       the server's terms ("" = none), in the first part only
     * @param required    names of the packs players cannot turn off (config requiredPacks), in the first part only
     * @param docsPerPack the packs' documents are shown one screen per pack (config consentDocs), else as a list on one
     */
    public record Manifest(List<PackInfo> packs, String terms, List<String> required, boolean docsPerPack) {
        public Manifest(List<PackInfo> packs, String terms) {
            this(packs, terms, List.of(), true);
        }

        public long wireBytes() {
            long n = 0;
            for (PackInfo p : this.packs) {
                n += p.wireBytes();
            }
            return n;
        }
    }

    public record Want(int fileId, int fromChunk) {
    }

    /** {@code data}: the bytes of chunk {@code index} of the file as sent (stored or deflated, {@link FileInfo#method}) */
    public record Chunk(int seq, int fileId, int index, byte[] data) {
    }

    // ---- encoding

    public static byte[] finished() {
        return new byte[]{FINISHED};
    }

    /**
     * the manifest in parts that each fit one record (Minecraft takes at most 1 MiB per payload from the server); a
     * pack with many files may be split over parts, its segments follow each other
     */
    public static List<byte[]> manifestParts(Manifest m) {
        List<List<PackInfo>> parts = new ArrayList<>();
        List<PackInfo> part = new ArrayList<>();
        long size = 0;
        for (PackInfo p : m.packs) {
            List<FileInfo> seg = new ArrayList<>();
            boolean first = true;
            // the first segment of a pack carries its document
            long head = 8 + p.name.length() * 3L + 2 + p.docName.length() * 3L + 4 + p.doc.length() * 3L;
            size += head;
            for (FileInfo f : p.files) {
                long n = 4 + 2 + f.path.length() * 3L + 8 + 8 + 1 + 32;
                if (size + n > MANIFEST_PART_BYTES && (!seg.isEmpty() || !part.isEmpty())) {
                    if (!seg.isEmpty()) {
                        part.add(first ? p.withFiles(seg) : new PackInfo(p.name, seg));
                        first = false;
                    }
                    parts.add(part);
                    part = new ArrayList<>();
                    seg = new ArrayList<>();
                    size = first ? head : 8 + p.name.length() * 3L;
                }
                seg.add(f);
                size += n;
            }
            part.add(first ? p.withFiles(seg) : new PackInfo(p.name, seg));
        }
        parts.add(part);
        List<byte[]> out = new ArrayList<>(parts.size());
        for (int k = 0; k < parts.size(); k++) {
            int index = k;
            List<PackInfo> segs = parts.get(k);
            out.add(write(MANIFEST, o -> {
                writeLong(o, index == 0 ? m.terms : "");
                List<String> req = index == 0 ? m.required : List.of();
                o.writeInt(req.size());
                for (String r : req) {
                    o.writeUTF(r);
                }
                o.writeBoolean(m.docsPerPack);
                o.writeInt(index);
                o.writeInt(parts.size());
                o.writeInt(segs.size());
                for (PackInfo p : segs) {
                    o.writeUTF(p.name);
                    o.writeUTF(p.docName);
                    writeLong(o, p.doc);
                    o.writeInt(p.files.size());
                    for (FileInfo f : p.files) {
                        o.writeInt(f.id);
                        o.writeUTF(f.path);
                        o.writeLong(f.rawSize);
                        o.writeLong(f.wireSize);
                        o.writeByte(f.method);
                        o.write(f.sha256);
                    }
                }
            }));
        }
        return out;
    }

    /** the wanted files in parts that each fit one record (Minecraft takes at most 32 KiB per payload from a client) */
    public static List<byte[]> requestParts(List<Want> wants) {
        List<byte[]> out = new ArrayList<>();
        for (int from = 0; from == 0 || from < wants.size(); from += REQUEST_PART) {
            List<Want> part = wants.subList(from, Math.min(wants.size(), from + REQUEST_PART));
            boolean last = from + REQUEST_PART >= wants.size();
            out.add(write(REQUEST, o -> {
                o.writeBoolean(last);
                o.writeInt(part.size());
                for (Want w : part) {
                    o.writeInt(w.fileId);
                    o.writeInt(w.fromChunk);
                }
            }));
        }
        return out;
    }

    /** chunk {@code index} of a file as sent ({@code wire}: all its bytes) */
    public static byte[] chunk(int seq, int fileId, int index, byte[] wire) {
        int off = index * CHUNK_BYTES;
        int len = Math.max(0, (int) Math.min(CHUNK_BYTES, wire.length - (long) off));
        return write(CHUNK, out -> {
            out.writeInt(seq);
            out.writeInt(fileId);
            out.writeInt(index);
            out.writeInt(len);
            out.write(wire, off, len);
        });
    }

    public static byte[] accept(byte[] shown) {
        return write(ACCEPT, out -> out.write(shown));
    }

    /** a string of any length (UTF-8 with an int length) */
    static void writeLong(DataOutputStream o, String s) throws IOException {
        byte[] b = s.getBytes(java.nio.charset.StandardCharsets.UTF_8);
        o.writeInt(b.length);
        o.write(b);
    }

    static String readLong(DataInputStream in, int max) throws IOException {
        int n = in.readInt();
        check(n >= 0 && n <= max, "text of " + n);
        byte[] b = new byte[n];
        in.readFully(b);
        return new String(b, java.nio.charset.StandardCharsets.UTF_8);
    }

    public static byte[] ack(int seq) {
        return write(ACK, out -> out.writeInt(seq));
    }

    public static byte[] queued(int position) {
        return write(QUEUED, out -> out.writeInt(position));
    }

    public static byte[] error(String message) {
        return write(ERROR, out -> out.writeUTF(message.length() > 1000 ? message.substring(0, 1000) : message));
    }

    public static byte[] cancel() {
        return new byte[]{CANCEL};
    }

    // ---- decoding

    public static DataInputStream body(byte[] msg) {
        return new DataInputStream(new ByteArrayInputStream(msg, 1, msg.length - 1));
    }

    /** one part of the manifest: the common values, its place, its pack segments */
    public record ManifestPart(String terms, List<String> required, boolean docsPerPack, int index, int count, List<PackInfo> segments) {
    }

    public static ManifestPart readManifestPart(DataInputStream in) throws IOException {
        String terms = readLong(in, 64 * 1024);
        int nr = in.readInt();
        check(nr >= 0 && nr <= MAX_PACKS, "required " + nr);
        List<String> required = new ArrayList<>(nr);
        for (int i = 0; i < nr; i++) {
            required.add(in.readUTF());
        }
        boolean docsPerPack = in.readBoolean();
        int index = in.readInt();
        int count = in.readInt();
        check(count > 0 && count <= MAX_FILES && index >= 0 && index < count, "part " + index + "/" + count);
        int np = in.readInt();
        check(np >= 0 && np <= MAX_PACKS, "packs " + np);
        List<PackInfo> packs = new ArrayList<>(np);
        int total = 0;
        for (int i = 0; i < np; i++) {
            String name = in.readUTF();
            String docName = in.readUTF();
            String doc = readLong(in, PackDocs.MAX_CHARS * 3 + 16);
            int nf = in.readInt();
            check(nf >= 0 && (total += nf) <= MAX_FILES, "files " + nf);
            List<FileInfo> files = new ArrayList<>(Math.min(nf, 4096));
            for (int j = 0; j < nf; j++) {
                int id = in.readInt();
                String path = in.readUTF();
                long raw = in.readLong();
                long wire = in.readLong();
                byte method = in.readByte();
                check(raw >= 0 && wire >= 0 && raw <= Integer.MAX_VALUE - 16 && wire <= Integer.MAX_VALUE - 16 && (method == 0 || method == 1),
                        "file " + path);
                byte[] sha = new byte[32];
                in.readFully(sha);
                files.add(new FileInfo(id, path, raw, wire, method, sha));
            }
            packs.add(new PackInfo(name, files, docName, doc));
        }
        return new ManifestPart(terms, List.copyOf(required), docsPerPack, index, count, packs);
    }

    /** a part of the request; {@code last}: the client asks for nothing more */
    public record Request(List<Want> wants, boolean last) {
    }

    public static Request readRequest(DataInputStream in) throws IOException {
        boolean last = in.readBoolean();
        int n = in.readInt();
        check(n >= 0 && n <= MAX_REQUEST_PART, "request " + n);
        List<Want> wants = new ArrayList<>(n);
        for (int i = 0; i < n; i++) {
            int id = in.readInt();
            int from = in.readInt();
            check(from >= 0, "chunk " + from);
            wants.add(new Want(id, from));
        }
        return new Request(wants, last);
    }

    public static Chunk readChunk(DataInputStream in) throws IOException {
        int seq = in.readInt();
        int fileId = in.readInt();
        int index = in.readInt();
        int len = in.readInt();
        check(len >= 0 && len <= MAX_CHUNK && index >= 0, "chunk " + len);
        byte[] data = new byte[len];
        in.readFully(data);
        return new Chunk(seq, fileId, index, data);
    }

    static void check(boolean ok, String what) throws IOException {
        if (!ok) {
            throw new IOException("bad server pack message: " + what);
        }
    }

    // ----

    private interface Body {
        void write(DataOutputStream out) throws IOException;
    }

    private static byte[] write(byte type, Body body) {
        try {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream(64);
            DataOutputStream out = new DataOutputStream(bytes);
            out.writeByte(type);
            body.write(out);
            out.flush();
            return bytes.toByteArray();
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }
}
