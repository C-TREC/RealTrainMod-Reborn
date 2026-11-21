package tw.com.c_trec.rtmr.compat.world;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;

import java.util.Collections;
import java.util.Comparator;
import java.util.IdentityHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicLong;

/**
 * The part of Forge 1.12 {@code ForgeChunkManager} RTM uses, on 1.20 chunk tickets.
 * <ul>
 * <li>{@link #forceChunk}: region ticket of level 31 (entity ticking, like a Forge forced chunk); when the ticket holds
 * more chunks than its depth, the oldest one is unforced (Forge behavior). Each RTM ticket has its own 1.20 ticket key,
 * so two RTM tickets forcing the same chunk (a train and its bogies) do not share (and unforce) one 1.20 ticket, as in
 * Forge where every ticket counted separately.</li>
 * <li>{@link #getMaxChunkDepthFor}: Forge default config {@code maximumChunksPerTicket} = 25.</li>
 * <li>Forge kept the tickets of a world ({@link #requestTicket} .. {@link #releaseTicket}) and saved them with it; here
 * they are kept per level ({@link #getTickets}) and saved by {@link RTMChunkTicketData}, which hands them back to the
 * chunk loaders after a restart (1.12 LoadingCallback, see jp.ngt.rtm.world.RTMChunkManager).</li>
 * <li>Forge 1.12 WorldServer#updateEntities kept ticking entities in a world without players while it had forced
 * chunks (vanilla stops after 300 ticks); 1.20 only does that for /forceload chunks, see {@link #keepLevelAwake}.</li>
 * </ul>
 */
public final class ForgeChunkManager {
    private static final TicketType<Key> RTM_TICKET = TicketType.create("rtm_chunk_loader", Comparator.comparingLong(Key::id).thenComparingLong(Key::chunk));
    private static final int FORCED_DISTANCE = 2; // ticket level 33 - 2 = 31: entity ticking
    private static final AtomicLong NEXT_ID = new AtomicLong();
    /** Forge ForgeChunkManager.tickets: the live tickets of each level (server thread only) */
    private static final Map<ServerLevel, Set<Ticket>> TICKETS = new IdentityHashMap<>();

    private ForgeChunkManager() {
    }

    public enum Type {
        NORMAL,
        ENTITY
    }

    /** the 1.20 ticket key: the RTM ticket (or a restore placeholder) and the chunk */
    record Key(long id, long chunk) {
    }

    public static final class Ticket {
        private final ServerLevel world;
        public final Type ticketType;
        private final long id = NEXT_ID.incrementAndGet();
        private final Set<ChunkPos> requestedChunks = new LinkedHashSet<>();
        private final CompoundTag modData = new CompoundTag();
        private int maxDepth = getMaxChunkDepthFor("rtm");
        private Entity entity;

        private Ticket(ServerLevel world, Type type) {
            this.world = world;
            this.ticketType = type;
        }

        public CompoundTag getModData() {
            return this.modData;
        }

        public void bindEntity(Entity entity) {
            this.entity = entity;
        }

        public Entity getEntity() {
            return this.entity;
        }

        public void setChunkListDepth(int depth) {
            this.maxDepth = Math.max(0, Math.min(depth, getMaxChunkDepthFor("rtm")));
        }

        public int getChunkListDepth() {
            return this.maxDepth;
        }

        public ServerLevel getLevel() {
            return this.world;
        }

        /** Forge Ticket#getChunkList */
        public Set<ChunkPos> getChunkList() {
            return Collections.unmodifiableSet(this.requestedChunks);
        }
    }

    public static Ticket requestTicket(Level world, Type type) {
        if (!(world instanceof ServerLevel)) {
            return null;
        }
        Ticket ticket = new Ticket((ServerLevel) world, type);
        TICKETS.computeIfAbsent(ticket.world, k -> new LinkedHashSet<>()).add(ticket);
        return ticket;
    }

    public static void forceChunk(Ticket ticket, ChunkPos chunk) {
        if (ticket == null || chunk == null) {
            return;
        }
        Set<Ticket> live = TICKETS.get(ticket.world);
        if (live == null || !live.contains(ticket)) {
            // Forge: "attempted to force load a chunk with an invalid ticket" (released, or of an unloaded level)
            return;
        }
        if (ticket.requestedChunks.add(chunk)) {
            ticket.world.getChunkSource().addRegionTicket(RTM_TICKET, chunk, FORCED_DISTANCE, new Key(ticket.id, chunk.toLong()));
        }
        if (ticket.requestedChunks.size() > ticket.getChunkListDepth()) {
            ChunkPos removed = ticket.requestedChunks.iterator().next();
            unforceChunk(ticket, removed);
        }
    }

    public static void unforceChunk(Ticket ticket, ChunkPos chunk) {
        if (ticket == null || chunk == null) {
            return;
        }
        if (ticket.requestedChunks.remove(chunk)) {
            ticket.world.getChunkSource().removeRegionTicket(RTM_TICKET, chunk, FORCED_DISTANCE, new Key(ticket.id, chunk.toLong()));
        }
    }

    public static void releaseTicket(Ticket ticket) {
        if (ticket == null) {
            return;
        }
        for (ChunkPos chunk : ticket.requestedChunks.toArray(new ChunkPos[0])) {
            unforceChunk(ticket, chunk);
        }
        Set<Ticket> set = TICKETS.get(ticket.world);
        if (set != null) {
            set.remove(ticket);
        }
    }

    /** Forge ForgeChunkManager.LoadingCallback + OrderedLoadingCallback (RTM implements both in one class) */
    public interface LoadingCallback {
        /** Forge OrderedLoadingCallback#ticketsLoaded(tickets, world, maxTicketCount): the tickets to keep */
        List<Ticket> ticketsLoaded(List<Ticket> tickets, Level world, int maxTicketCount);

        /** Forge LoadingCallback#ticketsLoaded: give the kept tickets back to their owners */
        void ticketsLoaded(List<Ticket> tickets, Level world);
    }

    private static LoadingCallback callback;

    /** Forge setForcedChunkLoadingCallback; also registers the save / restore of the tickets ({@link RTMChunkTicketData}) */
    public static void setForcedChunkLoadingCallback(LoadingCallback cb) {
        if (callback == null) {
            RTMChunkTicketData.register();
        }
        callback = cb;
    }

    static LoadingCallback getCallback() {
        return callback;
    }

    public static int getMaxChunkDepthFor(String modId) {
        return 25;
    }

    /** the live tickets of a level (Forge getPersistentChunksFor / the saved ticket list) */
    public static Set<Ticket> getTickets(ServerLevel level) {
        Set<Ticket> set = TICKETS.get(level);
        return set == null ? Collections.emptySet() : Collections.unmodifiableSet(set);
    }

    /** the level is gone (unload / server stop): its 1.20 tickets went with it */
    public static void onLevelUnload(ServerLevel level) {
        TICKETS.remove(level);
    }

    /**
     * Forge 1.12 WorldServer#updateEntities: {@code if (playerEntities.isEmpty() && getPersistentChunks().isEmpty())}
     * counts the 300 idle ticks; with forced chunks the world keeps ticking. Called at the start of each level tick.
     */
    public static void keepLevelAwake(ServerLevel level) {
        Set<Ticket> set = TICKETS.get(level);
        if (set == null) {
            return;
        }
        for (Ticket ticket : set) {
            if (!ticket.requestedChunks.isEmpty()) {
                level.resetEmptyTime();
                return;
            }
        }
    }

    /** a temporary ticket holding a chunk loaded while a saved ticket waits for its owner (Forge loaded the chunk) */
    static void addPlaceholder(ServerLevel level, long id, ChunkPos chunk) {
        level.getChunkSource().addRegionTicket(RTM_TICKET, chunk, FORCED_DISTANCE, new Key(-id, chunk.toLong()));
    }

    static void removePlaceholder(ServerLevel level, long id, ChunkPos chunk) {
        level.getChunkSource().removeRegionTicket(RTM_TICKET, chunk, FORCED_DISTANCE, new Key(-id, chunk.toLong()));
    }

    static long nextId() {
        return NEXT_ID.incrementAndGet();
    }
}
