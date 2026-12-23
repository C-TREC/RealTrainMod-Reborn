package tw.com.c_trec.rtmr.chunk;

import it.unimi.dsi.fastutil.longs.AbstractLong2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectLinkedOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectRBTreeMap;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.objects.AbstractObjectSet;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import it.unimi.dsi.fastutil.objects.ObjectIterator;
import it.unimi.dsi.fastutil.objects.ReferenceOpenHashSet;
import net.minecraft.server.level.ChunkHolder;
import net.minecraft.server.level.ChunkLevel;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.FullChunkStatus;
import net.minecraft.server.level.Ticket;
import net.minecraft.util.SortedArraySet;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.NoSuchElementException;

/**
 * The server's per-tick chunk bookkeeping without the full scans (RTM.cfg Server/fastChunkBookkeeping).
 * <p>
 * Vanilla walks every chunk holder of a level every tick twice (ServerChunkCache#tickChunks asks each one for its
 * ticking chunk, ChunkMap#processUnloads asks each one whether it needs saving) and every chunk with a ticket once
 * (DistanceManager#purgeStaleTickets looks for timed-out tickets). A server with chunks kept loaded far apart has
 * many more holders than loaded chunks: each lone ticket brings a ring of holders that are never loaded. Here the
 * three loops get only the entries that can answer yes, kept up to date where vanilla changes them:
 * <ul>
 * <li>tickChunks: the holders whose ticket level makes them block ticking (only those have a ticking chunk);</li>
 * <li>processUnloads: the holders accessible since their last save (the others are skipped by saveChunkIfNeeded at
 * once), in the order of the chunk map;</li>
 * <li>purgeStaleTickets: the chunks holding a ticket with a time limit (only those can time out); every 400th purge
 * still walks every chunk, in case a ticket came in some other way.</li>
 * </ul>
 * The loops themselves are vanilla's: the same chunks tick, the same chunks are saved in the same order and the same
 * tickets time out.
 */
public final class ChunkBookkeeping {
    /** RTM.cfg Server/fastChunkBookkeeping; false = vanilla's full scans (the lists are kept up to date either way) */
    public static volatile boolean enabled = true;

    /** every so many purges the whole ticket map is walked as in vanilla */
    private static final int FULL_PURGE_EVERY = 400;

    private ChunkBookkeeping() {
    }

    /** per ChunkMap (one per level) */
    public static final class State {
        private long nextSeq;
        /** holders whose ticket level is block ticking or stronger (at their last updateFutures) */
        private final ReferenceOpenHashSet<ChunkHolder> ticking = new ReferenceOpenHashSet<>();
        /** holders accessible since their last save, by their place in the chunk map */
        private final Long2ObjectRBTreeMap<ChunkHolder> saveCandidates = new Long2ObjectRBTreeMap<>();

        public int tickingCount() {
            return this.ticking.size();
        }

        public int saveCandidateCount() {
            return this.saveCandidates.size();
        }
    }

    // ---- kept up to date (server thread)

    /** ChunkMap#updateChunkScheduling put the holder into the updating chunk map (new, or back from pending unload) */
    public static void onPut(ChunkMap map, ChunkHolder holder) {
        State st = ((ChunkMapBookkeeping) map).rtmr$bookkeeping();
        ChunkHolderBookkeeping h = (ChunkHolderBookkeeping) holder;
        h.rtmr$setMap(map);
        removeSave(st, holder);
        // a put moves the holder to the end of the (linked) chunk map
        h.rtmr$setSeq(++st.nextSeq);
        if (holder.wasAccessibleSinceLastSave()) {
            addSave(st, holder);
        }
    }

    /** end of ChunkHolder#updateFutures: its futures match its ticket level now */
    public static void onFuturesUpdated(ChunkMap map, ChunkHolder holder) {
        State st = ((ChunkMapBookkeeping) map).rtmr$bookkeeping();
        ChunkHolderBookkeeping h = (ChunkHolderBookkeeping) holder;
        if (h.rtmr$map() == null) h.rtmr$setMap(map);
        if (ChunkLevel.fullStatus(holder.getTicketLevel()).isOrAfter(FullChunkStatus.BLOCK_TICKING)) {
            st.ticking.add(holder);
        } else {
            st.ticking.remove(holder);
        }
        accessibilityChanged(st, holder);
    }

    /** end of ChunkHolder#refreshAccessibility */
    public static void onAccessibilityRefreshed(ChunkHolder holder) {
        ChunkMap map = ((ChunkHolderBookkeeping) holder).rtmr$map();
        if (map != null) {
            accessibilityChanged(((ChunkMapBookkeeping) map).rtmr$bookkeeping(), holder);
        }
    }

    private static void accessibilityChanged(State st, ChunkHolder holder) {
        if (holder.wasAccessibleSinceLastSave()) {
            addSave(st, holder);
        } else {
            removeSave(st, holder);
        }
    }

    private static void addSave(State st, ChunkHolder holder) {
        ChunkHolderBookkeeping h = (ChunkHolderBookkeeping) holder;
        if (h.rtmr$saveKey() < 0L) {
            long key = h.rtmr$seq();
            st.saveCandidates.put(key, holder);
            h.rtmr$setSaveKey(key);
        }
    }

    private static void removeSave(State st, ChunkHolder holder) {
        ChunkHolderBookkeeping h = (ChunkHolderBookkeeping) holder;
        long key = h.rtmr$saveKey();
        if (key >= 0L) {
            if (st.saveCandidates.get(key) == holder) st.saveCandidates.remove(key);
            h.rtmr$setSaveKey(-1L);
        }
    }

    // ---- the loops

    /**
     * ServerChunkCache#tickChunks: the holders that can have a ticking chunk, among those vanilla walks (the visible
     * chunk map). Vanilla shuffles the chunks it finds, so the order does not matter.
     */
    public static Iterable<ChunkHolder> tickingHolders(State st, Long2ObjectLinkedOpenHashMap<ChunkHolder> visible,
                                                       Long2ObjectLinkedOpenHashMap<ChunkHolder> updating) {
        List<ChunkHolder> out = new ArrayList<>(st.ticking.size());
        for (Iterator<ChunkHolder> it = st.ticking.iterator(); it.hasNext(); ) {
            ChunkHolder h = it.next();
            long pos = h.getPos().toLong();
            if (visible.get(pos) == h) {
                out.add(h);
            } else if (updating.get(pos) != h) {
                it.remove(); // unloaded
            }
        }
        return out;
    }

    /**
     * ChunkMap#processUnloads, its save loop: the holders accessible since their last save, in the order of the visible
     * chunk map (vanilla stops after 20 saves, so the order decides which ones are saved first).
     */
    public static ObjectArrayList<ChunkHolder> saveCandidates(State st, Long2ObjectLinkedOpenHashMap<ChunkHolder> visible,
                                                              Long2ObjectLinkedOpenHashMap<ChunkHolder> updating) {
        ObjectArrayList<ChunkHolder> out = new ObjectArrayList<>(st.saveCandidates.size());
        for (ObjectIterator<Long2ObjectMap.Entry<ChunkHolder>> it = st.saveCandidates.long2ObjectEntrySet().iterator(); it.hasNext(); ) {
            Long2ObjectMap.Entry<ChunkHolder> e = it.next();
            ChunkHolder h = e.getValue();
            long pos = h.getPos().toLong();
            if (visible.get(pos) == h) {
                out.add(h);
            } else if (updating.get(pos) != h) {
                it.remove(); // unloaded; a holder coming back from pending unload is put again (onPut)
                ((ChunkHolderBookkeeping) h).rtmr$setSaveKey(-1L);
            }
        }
        return out;
    }

    /** DistanceManager#addTicket: a ticket with a time limit */
    public static boolean hasTimeLimit(Ticket<?> ticket) {
        return ticket.getType().timeout() != 0L;
    }

    /** DistanceManager#purgeStaleTickets: true = walk every chunk as vanilla this time */
    public static boolean fullPurge(int purgeCount) {
        return !enabled || purgeCount % FULL_PURGE_EVERY == 0;
    }

    /**
     * DistanceManager#purgeStaleTickets: the entries of the ticket map whose chunk holds a ticket with a time limit,
     * for vanilla's loop (fastIterator, getLongKey, getValue, remove). A chunk left without such a ticket drops out.
     */
    public static <V extends SortedArraySet<Ticket<?>>> Long2ObjectMap.FastEntrySet<V> timedEntries(Long2ObjectOpenHashMap<V> tickets, LongOpenHashSet timed) {
        return new TimedEntrySet<>(tickets, timed);
    }

    private static boolean holdsTimed(SortedArraySet<Ticket<?>> set) {
        for (Ticket<?> t : set) {
            if (hasTimeLimit(t)) return true;
        }
        return false;
    }

    private static final class TimedEntrySet<V extends SortedArraySet<Ticket<?>>> extends AbstractObjectSet<Long2ObjectMap.Entry<V>>
            implements Long2ObjectMap.FastEntrySet<V> {
        private final Long2ObjectOpenHashMap<V> tickets;
        private final LongOpenHashSet timed;

        TimedEntrySet(Long2ObjectOpenHashMap<V> tickets, LongOpenHashSet timed) {
            this.tickets = tickets;
            this.timed = timed;
        }

        @Override
        public int size() {
            return this.timed.size();
        }

        @Override
        public ObjectIterator<Long2ObjectMap.Entry<V>> iterator() {
            return new It();
        }

        @Override
        public ObjectIterator<Long2ObjectMap.Entry<V>> fastIterator() {
            return new It();
        }

        private final class It implements ObjectIterator<Long2ObjectMap.Entry<V>> {
            private final long[] keys = TimedEntrySet.this.timed.toLongArray();
            private int index;
            private Long2ObjectMap.Entry<V> next;
            private Long2ObjectMap.Entry<V> last;

            /** the entry handed out last is done: drop its chunk when no ticket with a time limit is left there */
            private void finishLast() {
                if (this.last != null) {
                    long key = this.last.getLongKey();
                    V set = TimedEntrySet.this.tickets.get(key);
                    if (set == null || !holdsTimed(set)) TimedEntrySet.this.timed.remove(key);
                    this.last = null;
                }
            }

            @Override
            public boolean hasNext() {
                if (this.next != null) return true;
                finishLast();
                while (this.index < this.keys.length) {
                    long key = this.keys[this.index++];
                    V set = TimedEntrySet.this.tickets.get(key);
                    if (set == null) {
                        TimedEntrySet.this.timed.remove(key);
                        continue;
                    }
                    this.next = new AbstractLong2ObjectMap.BasicEntry<>(key, set);
                    return true;
                }
                return false;
            }

            @Override
            public Long2ObjectMap.Entry<V> next() {
                if (!hasNext()) throw new NoSuchElementException();
                this.last = this.next;
                this.next = null;
                return this.last;
            }

            @Override
            public void remove() {
                if (this.last == null) throw new IllegalStateException();
                long key = this.last.getLongKey();
                TimedEntrySet.this.tickets.remove(key);
                TimedEntrySet.this.timed.remove(key);
                this.last = null;
            }
        }
    }
}
