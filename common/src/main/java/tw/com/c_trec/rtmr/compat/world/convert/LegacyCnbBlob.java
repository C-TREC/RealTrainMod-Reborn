package tw.com.c_trec.rtmr.compat.world.convert;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.GZIPInputStream;
import java.util.zip.InflaterInputStream;

/**
 * Decoder of the Chisels &amp; Bits voxel blob of 1.12.2 C&amp;B (upstream 14.x and the 14.33.1-retro backport)
 * and of the 1.7.10 port (Chisels &amp; Bits: Retro). Pure Java (no Minecraft classes), so it can
 * run on old region files without the game.
 * <p>
 * Tile entity NBT ({@code TileEntityBlockChiseled}, item {@code BlockEntityTag}): {@code X} = versioned blob (below),
 * {@code v} = pre-versioned blob (gzip of 4096 big-endian shorts = numeric state ids; written by early C&amp;B and
 * converted on load), {@code b} primary state, {@code lv} light, {@code s} side flags, {@code nc} normal cube (all
 * derived from the voxels, not needed here).
 * <p>
 * Versioned blob = zlib stream of: varint format; palette (varint count, then per entry: format 0/3 varint state id,
 * format 1 string(name) + varint meta, format 2/4 string(name?prop=value&amp;...) + string(unused)); varint byteOffset;
 * varint byteCount; byteCount bytes of big-endian ints holding the voxels as palette indices of
 * {@code max(1, bits(count - 1))} bits each, most significant bit first, ints filled from bit 0 upwards and the first
 * {@code byteOffset / 4} ints (all zero) left out. Voxel {@code i} is the 1/16 cell {@code x | y << 4 | z << 8}.
 * Formats 3/4 (Retro fine bits, 1/32..1/128) append: varint subdivision s, varint palette size, palette (varint id or
 * one string), varint cell count, per cell varint index delta + s^3 palette bytes ({@code lx + s * (ly + s * lz)}).
 * <p>
 * State ids: 1.12 {@code Block.getStateId} = {@code id | meta << 12} (world id table), with JustEnoughIDs
 * {@code id << 4 | meta} for ids above 4095; 1.7.10 Retro {@code id | meta << 16}. Cross-world names: 1.12 the block
 * state ({@code minecraft%3Astone?variant=granite}), 1.7.10 {@code name?meta=N}.
 */
public final class LegacyCnbBlob {
    public static final int FORMAT_LEGACY_SHORTS = -1;
    public static final int FORMAT_COMPACT = 0;
    public static final int FORMAT_CROSSWORLD_LEGACY = 1;
    public static final int FORMAT_CROSSWORLD = 2;
    public static final int FORMAT_FINE = 3;
    public static final int FORMAT_CROSSWORLD_FINE = 4;
    public static final int CELLS = 4096;

    /** palette key: a numeric state id of the world ({@link Integer}), a cross-world name ({@link Named}) */
    public record Named(String name, Map<String, String> properties, int meta) {
        @Override
        public String toString() {
            return this.meta >= 0 ? this.name + "@" + this.meta : this.name + this.properties;
        }
    }

    public final int format;
    /** palette keys ({@link Integer} state id / {@link Named}); index 0 is the first key the blob listed */
    public final List<Object> palette;
    /** palette index of every 1/16 cell, index {@code x | y << 4 | z << 8} (split fine cells: their most common bit) */
    public final int[] cells;
    /** fine subdivision (1 = none) and the number of split cells */
    public final int subdivision, fineCells;
    /** the split (fine) cells */
    public final java.util.BitSet split;
    /**
     * the bits of every split cell as palette indices, in the old order {@code lx + s * (ly + s * lz)}; null for cells
     * that are not split (indexed like {@link #cells})
     */
    public final int[][] fine;

    private LegacyCnbBlob(int format, List<Object> palette, int[] cells, int subdivision, int fineCells, java.util.BitSet split, int[][] fine) {
        this.split = split;
        this.fine = fine;
        this.format = format;
        this.palette = palette;
        this.cells = cells;
        this.subdivision = subdivision;
        this.fineCells = fineCells;
    }

    /** palette index of the cell at (x, y, z), 0..15 each */
    public int at(int x, int y, int z) {
        return this.cells[x | y << 4 | z << 8];
    }

    /** cells per palette index */
    public int[] counts() {
        int[] n = new int[this.palette.size()];
        for (int c : this.cells) n[c]++;
        return n;
    }

    // ================================================================== decoding

    /** the versioned {@code X} blob */
    public static LegacyCnbBlob decode(byte[] x) throws IOException {
        byte[] raw;
        try (InputStream in = new InflaterInputStream(new ByteArrayInputStream(x))) {
            raw = in.readAllBytes();
        }
        Reader r = new Reader(raw);
        int format = r.varInt();
        boolean fine = format == FORMAT_FINE || format == FORMAT_CROSSWORLD_FINE;
        if (format < FORMAT_COMPACT || format > FORMAT_CROSSWORLD_FINE) throw new IOException("unknown C&B blob format " + format);

        Keys keys = new Keys();
        int types = r.varInt();
        if (types < 1 || types > CELLS * 64) throw new IOException("bad palette size " + types);
        int[] main = new int[types];
        for (int i = 0; i < types; i++) {
            Object key = switch (format) {
                case FORMAT_COMPACT, FORMAT_FINE -> r.varInt();
                case FORMAT_CROSSWORLD_LEGACY -> {
                    String name = r.string();
                    yield new Named(name, Map.of(), r.varInt());
                }
                default -> {
                    String name = r.string();
                    r.string(); // "extra data for later use", always empty
                    yield parseName(name);
                }
            };
            main[i] = keys.index(key);
        }
        int byteOffset = r.varInt();
        int byteCount = r.varInt();
        if (byteOffset < 0 || byteCount < 0 || r.pos + byteCount > raw.length) throw new IOException("bad bit section " + byteOffset + "/" + byteCount);

        int bitsPer = Math.max(1, Integer.SIZE - Integer.numberOfLeadingZeros(types - 1));
        int intOffset = byteOffset / 4, intCount = byteCount / 4, start = r.pos;
        int[] cells = new int[CELLS];
        long bit = 0;
        for (int c = 0; c < CELLS; c++) {
            int index = 0;
            for (int b = bitsPer - 1; b >= 0; b--, bit++) {
                int k = (int) (bit >>> 5) - intOffset;
                if (k >= 0 && k < intCount) {
                    int p = start + k * 4;
                    int word = (raw[p] & 0xff) << 24 | (raw[p + 1] & 0xff) << 16 | (raw[p + 2] & 0xff) << 8 | (raw[p + 3] & 0xff);
                    if ((word >>> (bit & 31) & 1) != 0) index |= 1 << b;
                }
            }
            // C&B reads an index outside the palette as an exception; treat it as the first entry
            cells[c] = main[index < types ? index : 0];
        }
        r.pos = start + byteCount;

        int sub = 1, fineCount = 0;
        java.util.BitSet split = new java.util.BitSet();
        int[][] fineBits = new int[CELLS][];
        if (fine) {
            sub = r.varInt();
            if (sub < 2 || sub > 8 || Integer.bitCount(sub) != 1) throw new IOException("bad fine subdivision " + sub);
            int size = r.varInt();
            if (size < 1 || size > 256) throw new IOException("bad fine palette size " + size);
            int[] fp = new int[size];
            for (int i = 0; i < size; i++) {
                fp[i] = keys.index(format == FORMAT_CROSSWORLD_FINE ? parseName(r.string()) : (Object) r.varInt());
            }
            int n = r.varInt();
            int c = -1, s3 = sub * sub * sub;
            int[] count = new int[size];
            for (int i = 0; i < n; i++) {
                c += r.varInt();
                if (c < 0 || c >= CELLS) throw new IOException("bad fine cell " + c);
                java.util.Arrays.fill(count, 0);
                int[] bits = new int[s3];
                for (int j = 0; j < s3; j++) {
                    int v = r.u8();
                    if (v >= size) throw new IOException("bad fine palette index " + v);
                    count[v]++;
                    bits[j] = fp[v];
                }
                fineBits[c] = bits;
                cells[c] = fp[mostCommon(count, fp, keys)];
                split.set(c);
                fineCount++;
            }
        }
        return new LegacyCnbBlob(format, keys.list, cells, sub, fineCount, split, fineBits);
    }

    /** the pre-versioned {@code v} blob: gzip of 4096 big-endian shorts (numeric state ids) */
    public static LegacyCnbBlob decodeLegacyShorts(byte[] v) throws IOException {
        byte[] raw;
        try (InputStream in = new GZIPInputStream(new ByteArrayInputStream(v))) {
            raw = in.readAllBytes();
        }
        if (raw.length < CELLS * 2) throw new IOException("short legacy blob: " + raw.length + " bytes");
        Keys keys = new Keys();
        int[] cells = new int[CELLS];
        DataInputStream d = new DataInputStream(new ByteArrayInputStream(raw));
        for (int c = 0; c < CELLS; c++) cells[c] = keys.index(d.readShort() & 0xffff);
        return new LegacyCnbBlob(FORMAT_LEGACY_SHORTS, keys.list, cells, 1, 0, new java.util.BitSet(), new int[CELLS][]);
    }

    /** the most common bit of a split cell; a tie prefers a solid bit over air (state id 0 / air name) */
    private static int mostCommon(int[] count, int[] fp, Keys keys) {
        int best = -1;
        for (int i = 0; i < count.length; i++) {
            if (count[i] == 0) continue;
            if (best < 0 || count[i] > count[best] || (count[i] == count[best] && isAir(keys.list.get(fp[best])) && !isAir(keys.list.get(fp[i])))) {
                best = i;
            }
        }
        return Math.max(best, 0);
    }

    /** a palette key that is air in every format (state id 0, minecraft:air) */
    public static boolean isAir(Object key) {
        if (key instanceof Integer i) return i == 0;
        return key instanceof Named n && (n.name.equals("minecraft:air") || n.name.equals("air") || n.name.isEmpty());
    }

    /** {@code minecraft%3Astone?variant=granite} (1.12) / {@code minecraft%3Astone?meta=1} (1.7.10 Retro) */
    public static Named parseName(String s) {
        String[] parts = s.split("[?&]");
        String name = decodeUrl(parts[0]);
        Map<String, String> props = new LinkedHashMap<>();
        int meta = -1;
        for (int i = 1; i < parts.length; i++) {
            if (parts[i].isEmpty()) continue;
            String[] kv = parts[i].split("=");
            if (kv.length != 2) continue;
            String k = decodeUrl(kv[0]), v = decodeUrl(kv[1]);
            if (k.equals("meta") && v.matches("\\d{1,2}")) meta = Integer.parseInt(v) & 15;
            else props.put(k, v);
        }
        if (meta >= 0 && props.isEmpty()) return new Named(name, Map.of(), meta);
        return new Named(name, Map.copyOf(props), -1);
    }

    private static String decodeUrl(String s) {
        try {
            return URLDecoder.decode(s, StandardCharsets.UTF_8);
        } catch (IllegalArgumentException e) {
            return s;
        }
    }

    /** unique palette keys in first-seen order */
    private static final class Keys {
        final List<Object> list = new ArrayList<>();
        final Map<Object, Integer> index = new HashMap<>();

        int index(Object key) {
            return this.index.computeIfAbsent(key, k -> {
                this.list.add(k);
                return this.list.size() - 1;
            });
        }
    }

    /** Minecraft PacketBuffer reads: varint (7 bits per byte, little end first), string = varint byte length + UTF-8 */
    private static final class Reader {
        final byte[] b;
        int pos;

        Reader(byte[] b) {
            this.b = b;
        }

        int u8() throws IOException {
            if (this.pos >= this.b.length) throw new IOException("blob ends early");
            return this.b[this.pos++] & 0xff;
        }

        int varInt() throws IOException {
            int v = 0;
            for (int i = 0; i < 5; i++) {
                int c = this.u8();
                v |= (c & 0x7f) << (7 * i);
                if ((c & 0x80) == 0) return v;
            }
            throw new IOException("varint too long");
        }

        String string() throws IOException {
            int n = this.varInt();
            if (n < 0 || this.pos + n > this.b.length) throw new IOException("bad string length " + n);
            String s = new String(this.b, this.pos, n, StandardCharsets.UTF_8);
            this.pos += n;
            return s;
        }
    }

    /** the bit of split cell {@code cell} at (lx, ly, lz), 0..subdivision-1 each (palette index) */
    public int fineAt(int cell, int lx, int ly, int lz) {
        int s = this.subdivision;
        return this.fine[cell][lx + s * (ly + s * lz)];
    }

    // ================================================================== 1.20.4 side helpers (pure Java)

    /**
     * Fine cells as C&amp;B Retro for 1.20.1 orders them ({@code FineCells}): cell {@code x * 256 + y * 16 + z}, bit
     * {@code (lx * s + ly) * s + lz}. {@code map} turns an old palette index into the new value. Returns per new cell
     * index the new values, null for cells that are not split.
     */
    public int[][] modernFine(int[] map) {
        int s = this.subdivision;
        int[][] out = new int[CELLS][];
        for (int c = 0; c < CELLS; c++) {
            int[] old = this.fine[c];
            if (old == null) continue;
            int[] bits = new int[old.length];
            for (int lx = 0; lx < s; lx++) {
                for (int ly = 0; ly < s; ly++) {
                    for (int lz = 0; lz < s; lz++) bits[(lx * s + ly) * s + lz] = map[old[lx + s * (ly + s * lz)]];
                }
            }
            int x = c & 15, y = c >> 4 & 15, z = c >> 8 & 15;
            out[x * 256 + y * 16 + z] = bits;
        }
        return out;
    }

    /**
     * Bit data of C&amp;B {@code SimpleStateEntryStorage}: palette index of cell {@code x * 256 + y * 16 + z}
     * at {@code index * width}, least significant bit first, in a {@link java.util.BitSet} (here its long words);
     * width = ceil(log2(palette size)). C&amp;B for 1.20.1 saves that BitSet as its byte array: {@link #packModernBytes}.
     *
     * @param modern palette index (1.20.4 palette) of every 1.12 cell ({@code x | y << 4 | z << 8})
     */
    public static long[] packModern(int[] modern, int paletteSize) {
        int width = paletteSize <= 1 ? 0 : 32 - Integer.numberOfLeadingZeros(paletteSize - 1);
        long[] data = new long[(CELLS * width + 63) / 64];
        if (width == 0) return data;
        for (int x = 0; x < 16; x++) {
            for (int y = 0; y < 16; y++) {
                for (int z = 0; z < 16; z++) {
                    int v = modern[x | y << 4 | z << 8];
                    long base = (long) (x * 256 + y * 16 + z) * width;
                    for (int b = 0; b < width; b++) {
                        if ((v >> b & 1) != 0) {
                            long bit = base + b;
                            data[(int) (bit >>> 6)] |= 1L << (bit & 63);
                        }
                    }
                }
            }
        }
        return data;
    }

    /**
     * {@link #packModern} as C&amp;B for 1.20.1 saves it: {@code BitSet.toByteArray()} (its
     * {@code SimpleStateEntryStorage} reads {@code getByteArray("data")}; a long array there reads as no bits at all)
     */
    public static byte[] packModernBytes(int[] modern, int paletteSize) {
        return java.util.BitSet.valueOf(packModern(modern, paletteSize)).toByteArray();
    }

    /** the long words of a saved C&amp;B bit set ({@link #packModernBytes} form), for {@link #unpackModern} */
    public static long[] modernWords(byte[] saved) {
        return java.util.BitSet.valueOf(saved).toLongArray();
    }

    /** inverse of {@link #packModern}: the value of 1.20.4 cell (x, y, z) */
    public static int unpackModern(long[] data, int paletteSize, int x, int y, int z) {
        int width = paletteSize <= 1 ? 0 : 32 - Integer.numberOfLeadingZeros(paletteSize - 1);
        long base = (long) (x * 256 + y * 16 + z) * width;
        int v = 0;
        for (int b = 0; b < width; b++) {
            long bit = base + b;
            int w = (int) (bit >>> 6);
            if (w < data.length && (data[w] >>> (bit & 63) & 1) != 0) v |= 1 << b;
        }
        return v;
    }

    /**
     * An LZ4 frame (what C&amp;B 1.20.4 reads with lz4-java's {@code LZ4FrameInputStream}) holding {@code data} as
     * uncompressed blocks: no LZ4 encoder needed. C&amp;B rewrites the block entity (compressed) as soon as it has
     * recalculated the statistics after loading.
     */
    public static byte[] lz4Frame(byte[] data) {
        ByteArrayOutputStream out = new ByteArrayOutputStream(data.length + 32);
        writeIntLE(out, 0x184D2204); // magic
        byte flg = 0x60;             // version 01, independent blocks, no checksums, no content size
        byte bd = 0x70;              // max block size 4 MB
        out.write(flg);
        out.write(bd);
        out.write((xxHash32(new byte[]{flg, bd}, 0) >>> 8) & 0xff);
        int max = 4 << 20;
        for (int off = 0; off < data.length; off += max) {
            int n = Math.min(max, data.length - off);
            writeIntLE(out, n | 0x80000000); // high bit: stored uncompressed
            out.write(data, off, n);
        }
        writeIntLE(out, 0); // end mark
        return out.toByteArray();
    }

    /**
     * The data of an LZ4 frame whose blocks are all stored uncompressed (what {@link #lz4Frame} writes), null for any
     * other frame: the converter reads back its own output without lz4-java.
     */
    public static byte[] lz4StoredData(byte[] frame) {
        if (frame.length < 7 || le32(frame, 0) != 0x184D2204 || (frame[4] & 0xff) != 0x60) return null;
        ByteArrayOutputStream out = new ByteArrayOutputStream(frame.length);
        int i = 7;
        while (i + 4 <= frame.length) {
            int n = le32(frame, i);
            i += 4;
            if (n == 0) return out.toByteArray();
            if ((n & 0x80000000) == 0) return null; // an LZ4-compressed block
            n &= 0x7fffffff;
            if (i + n > frame.length) return null;
            out.write(frame, i, n);
            i += n;
        }
        return null;
    }

    private static void writeIntLE(ByteArrayOutputStream out, int v) {
        out.write(v);
        out.write(v >>> 8);
        out.write(v >>> 16);
        out.write(v >>> 24);
    }

    /** xxHash32 (the LZ4 frame header checksum) */
    static int xxHash32(byte[] b, int seed) {
        final int p1 = 0x9E3779B1, p2 = 0x85EBCA77, p3 = 0xC2B2AE3D, p4 = 0x27D4EB2F, p5 = 0x165667B1;
        int len = b.length, i = 0, h;
        if (len >= 16) {
            int v1 = seed + p1 + p2, v2 = seed + p2, v3 = seed, v4 = seed - p1;
            for (; i <= len - 16; i += 16) {
                v1 = Integer.rotateLeft(v1 + le32(b, i) * p2, 13) * p1;
                v2 = Integer.rotateLeft(v2 + le32(b, i + 4) * p2, 13) * p1;
                v3 = Integer.rotateLeft(v3 + le32(b, i + 8) * p2, 13) * p1;
                v4 = Integer.rotateLeft(v4 + le32(b, i + 12) * p2, 13) * p1;
            }
            h = Integer.rotateLeft(v1, 1) + Integer.rotateLeft(v2, 7) + Integer.rotateLeft(v3, 12) + Integer.rotateLeft(v4, 18);
        } else {
            h = seed + p5;
        }
        h += len;
        for (; i <= len - 4; i += 4) h = Integer.rotateLeft(h + le32(b, i) * p3, 17) * p4;
        for (; i < len; i++) h = Integer.rotateLeft(h + (b[i] & 0xff) * p5, 11) * p1;
        h ^= h >>> 15;
        h *= p2;
        h ^= h >>> 13;
        h *= p3;
        h ^= h >>> 16;
        return h;
    }

    private static int le32(byte[] b, int i) {
        return (b[i] & 0xff) | (b[i + 1] & 0xff) << 8 | (b[i + 2] & 0xff) << 16 | (b[i + 3] & 0xff) << 24;
    }
}
