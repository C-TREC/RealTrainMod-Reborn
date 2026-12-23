package tw.com.c_trec.rtmr.compat.world.convert;

import jp.ngt.rtm.RTMCore;
import net.minecraft.nbt.CompoundTag;

import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Per-world conversion counters ("block rtm:large_rail_base", "te rtm:terailcore", "entity rtm:electric_car",
 * "mapped block uptodate:stone:1", "placeholder block chisel:marble:0", "placeholder block RTM:LRLBase", ...), kept in the world record. Chunks are upgraded
 * on background threads. The first occurrence of every dropped / placeholder id is logged.
 */
public final class ConversionStats {
    private final Map<String, AtomicLong> counts = new ConcurrentHashMap<>();
    private volatile boolean dirty;
    /** something was counted since this record was loaded (the counts read from the world record do not count) */
    private volatile boolean addedThisRun;

    public void add(String key, long n) {
        if (n == 0) return;
        AtomicLong c = this.counts.computeIfAbsent(key, k -> new AtomicLong());
        long before = c.getAndAdd(n);
        this.dirty = true;
        this.addedThisRun = true;
        if (before == 0 && (key.startsWith("dropped") || key.startsWith("placeholder") || key.startsWith("unknown"))) {
            RTMCore.LOGGER.warn("[RTM world conversion] {}: {}", key, describe(key));
        }
    }

    public void inc(String key) {
        this.add(key, 1);
    }

    private static String describe(String key) {
        if (key.startsWith("dropped")) return "removed: RTM test content or data whose block / owner is gone (logged once per id)";
        if (key.startsWith("placeholder")) return "no 1.20.1 equivalent, kept as an inert rtm:legacy placeholder with the original data, restorable later (logged once per id)";
        return "unknown id (logged once per id)";
    }

    /** whether this run converted anything (LegacyWorldConversion logs the totals at the server stop only then) */
    public boolean addedThisRun() {
        return this.addedThisRun;
    }

    public boolean takeDirty() {
        boolean d = this.dirty;
        this.dirty = false;
        return d;
    }

    public Map<String, Long> snapshot() {
        Map<String, Long> m = new TreeMap<>();
        this.counts.forEach((k, v) -> m.put(k, v.get()));
        return m;
    }

    CompoundTag write() {
        CompoundTag t = new CompoundTag();
        this.counts.forEach((k, v) -> t.putLong(k, v.get()));
        return t;
    }

    void read(CompoundTag t) {
        for (String k : t.getAllKeys()) this.counts.computeIfAbsent(k, x -> new AtomicLong()).set(t.getLong(k));
    }
}
