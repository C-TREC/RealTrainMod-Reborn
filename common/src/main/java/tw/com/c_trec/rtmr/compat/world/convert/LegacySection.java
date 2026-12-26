package tw.com.c_trec.rtmr.compat.world.convert;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;

/**
 * The blocks of one section of a pre-1.13 chunk, with the world's own numeric ids. Minecraft stored an id as its low 8
 * bits in {@code Blocks}, 4 more in {@code Add} and the metadata in {@code Data}. JustEnoughIDs (1.12.2) lifts the limit
 * of 4095 ids: its sections have an int array {@value #PALETTE} of {@code id << 4 | metadata}, and {@code Blocks} and
 * {@code Data} together hold the position in that array ({@code Blocks << 4 | Data}). One world can have both kinds.
 */
final class LegacySection {
    private static final int SIZE = 4096;
    private static final String PALETTE = "Palette";

    private final CompoundTag tag;
    final int y;
    /** id << 4 | metadata by block index (y << 8 | z << 4 | x) */
    private final int[] states = new int[SIZE];
    private boolean changed;

    private LegacySection(CompoundTag tag) {
        this.tag = tag;
        this.y = tag.getByte("Y");
    }

    /** null when the section has no block array */
    static LegacySection read(CompoundTag tag) {
        byte[] blocks = tag.getByteArray("Blocks");
        if (blocks.length != SIZE) return null;
        byte[] add = nibbles(tag, "Add"), data = nibbles(tag, "Data");
        int[] palette = tag.contains(PALETTE, Tag.TAG_INT_ARRAY) ? tag.getIntArray(PALETTE) : null;
        LegacySection s = new LegacySection(tag);
        for (int i = 0; i < SIZE; i++) {
            int v = (blocks[i] & 255) << 4 | nibble(data, i);
            // a negative entry is a state without an id in the old game
            s.states[i] = palette != null ? Math.max(palette[v], 0) : nibble(add, i) << 12 | v;
        }
        s.changed = palette != null;
        return s;
    }

    int id(int index) {
        return this.states[index] >> 4;
    }

    int meta(int index) {
        return this.states[index] & 15;
    }

    void set(int index, int id, int meta) {
        this.states[index] = id << 4 | meta & 15;
        this.changed = true;
    }

    /** back into the tag as vanilla's upgrade reads it; only vanilla's own ids (below 256) may be left */
    void write() {
        if (!this.changed) return;
        byte[] blocks = new byte[SIZE], data = new byte[SIZE / 2];
        for (int i = 0; i < SIZE; i++) {
            blocks[i] = (byte) this.id(i);
            data[i >> 1] |= (byte) (this.meta(i) << ((i & 1) << 2));
        }
        this.tag.putByteArray("Blocks", blocks);
        this.tag.putByteArray("Data", data);
        this.tag.remove("Add");
        this.tag.remove(PALETTE);
    }

    private static byte[] nibbles(CompoundTag tag, String key) {
        byte[] a = tag.getByteArray(key);
        return a.length == SIZE / 2 ? a : new byte[SIZE / 2];
    }

    private static int nibble(byte[] a, int i) {
        return a[i >> 1] >> ((i & 1) << 2) & 15;
    }
}
