package tw.com.c_trec.rtmr.ngtlib.renderer.model;

import java.util.Map;
import java.util.TreeMap;

/**
 * Which parts of the geometry spill file ({@link GeometryRelease}) are in use. A part is given back when its geometry
 * object is gone (a pack reload makes new ones) and later writes go there first, so the file does not grow by a copy
 * of every model per reload. Not thread safe: the caller holds the lock of the file.
 */
final class SpillSpace {
    /** free parts by offset, with their length; neighbours are joined and none touches {@link #end} */
    private final TreeMap<Long, Long> free = new TreeMap<>();
    private long end;

    /** where a write of this length goes: the first free part that holds it, else the end of the file */
    long allocate(int length) {
        for (Map.Entry<Long, Long> e : this.free.entrySet()) {
            long size = e.getValue();
            if (size >= length) {
                long offset = e.getKey();
                this.free.remove(offset);
                if (size > length) {
                    this.free.put(offset + length, size - length);
                }
                return offset;
            }
        }
        long offset = this.end;
        this.end += length;
        return offset;
    }

    void free(long offset, int length) {
        long size = length;
        Map.Entry<Long, Long> before = this.free.floorEntry(offset);
        if (before != null && before.getKey() + before.getValue() == offset) {
            this.free.remove(before.getKey());
            offset = before.getKey();
            size += before.getValue();
        }
        Long after = this.free.remove(offset + size);
        if (after != null) {
            size += after;
        }
        if (offset + size == this.end) {
            this.end = offset;
        } else {
            this.free.put(offset, size);
        }
    }

    /** the length the file needs */
    long end() {
        return this.end;
    }

    long freeBytes() {
        long sum = 0L;
        for (long size : this.free.values()) {
            sum += size;
        }
        return sum;
    }
}
