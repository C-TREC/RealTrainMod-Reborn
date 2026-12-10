package tw.com.c_trec.rtmr.compat.world.convert;

import jp.ngt.rtm.RTMCore;
import tw.com.c_trec.rtmr.platform.event.ServerChunkEvents;
import tw.com.c_trec.rtmr.platform.event.ServerEntityEvents;
import dev.architectury.event.events.common.LifecycleEvent;
import dev.architectury.event.events.common.TickEvent;
import tw.com.c_trec.rtmr.platform.event.ServerPlayConnectionEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.storage.LevelResource;

import java.nio.file.Files;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Function;
import java.util.function.Predicate;

/**
 * Restores placeholders of converted old worlds once their content exists.
 * <p>
 * A world converted by an earlier version keeps everything that had no 1.20.4 equivalent at that time as an inert
 * placeholder holding the original data: RTM entities ({@code rtm:legacy_placeholder} entity, e.g. 1.7.10 cars,
 * planes, bullets and 1.12 NPCs before the entities were ported), RTM blocks ({@code rtm:legacy_placeholder} block
 * entity) and items ({@code rtm:legacy_placeholder} item stacks). When such a placeholder is loaded and its original
 * content now converts (the same {@link LegacyIds} / {@link LegacyNbt} rules a fresh conversion applies), it is
 * replaced by the converted content: entities and blocks when their chunk / entity loads, item stacks in containers,
 * item frames, dropped items, mob equipment, player inventories (on join, and when they tick: {@link
 * LegacyPlaceholders.ItemLegacyPlaceholder}) and ender chests. Placeholders that still have no equivalent stay as they are.
 * <p>
 * Other mods' content (blocks in {@link LegacyPlaceholderStore}, placeholder items / entities) is restored through
 * {@link LegacyMappings} (user decision 2026-11-14): json mappings (config / mod data / data packs), the Java
 * restorers registered here, and the optional same-name rule. Chunks are only looked at when they hold a placeholder
 * block and some mapping exists, and the store palette is checked before decoding, so worlds without matching content
 * pay almost nothing. Restored store entries are archived, never deleted. Active in worlds with the conversion record
 * ({@link LegacyWorld#FILE_NAME}) or a placeholder store.
 */
public final class LegacyRestore {
    /** other mods' item restorers: placeholder stack -> restored stack, or null when it is not theirs */
    private static final List<Function<ItemStack, ItemStack>> ITEM_RESTORERS = new CopyOnWriteArrayList<>();
    private static final Deque<Object[]> CHUNKS = new ArrayDeque<>();
    private static final Deque<Entity> ENTITIES = new ArrayDeque<>();
    /** loaded chunks per dimension (re-processing after a mapping reload / option change) */
    private static final Map<ResourceKey<Level>, it.unimi.dsi.fastutil.longs.LongOpenHashSet> LOADED = new HashMap<>();
    private static LegacyWorld world;
    /** the world was converted (record) or has a placeholder store */
    private static boolean active;
    private static int logged;
    /** dev counters: chunks looked at for stored placeholders, blocks restored through mappings */
    static long storeChecks, mappedBlocks;

    private LegacyRestore() {
    }

    /**
     * Another mod restores its own placeholder item stacks ({@code rtm:legacy_placeholder} with
     * {@code tag.Legacy = {Name, Meta, Source, Tag}}): {@code f} returns the restored stack or null. Applied to the same
     * places as RTM's own items (containers, item frames, dropped items, players, ender chests).
     */
    public static void registerItemRestorer(Function<ItemStack, ItemStack> f) {
        ITEM_RESTORERS.add(f);
    }

    /**
     * Another mod restores its stored placeholder blocks ({@link LegacyPlaceholderStore.Entry}) of the given old
     * registry names (exact, as the old id table had them, or {@code "namespace:*"}): the restorer sets the block /
     * block entity and returns true; the entry is then archived. Runs when chunks load and for {@code /rtm legacy restore}.
     */
    public static void registerBlockRestorer(Collection<String> oldNames, LegacyMappings.BlockRestorer r) {
        LegacyMappings.registerBlockRestorer(oldNames, r);
    }

    /** Another mod restores its placeholder entities ({@code Legacy = {Name, Source, Entity}}): returns the new entity (not added) or null. */
    public static void registerEntityRestorer(Collection<String> oldNames, LegacyMappings.EntityRestorer r) {
        LegacyMappings.registerEntityRestorer(oldNames, r);
    }

    static void init() {
        LifecycleEvent.SERVER_BEFORE_START.register(server -> {
            LegacyWorld w = LegacyWorld.forRoot(LegacyWorldConversion.root(server));
            world = w.isLegacy() ? w : null;
            active = world != null || Files.isDirectory(LegacyWorldConversion.root(server).resolve(LegacyPlaceholderStore.DIR));
            logged = 0;
            LegacyMappings.reload(server);
        });
        // vanilla /reload: data pack mappings (and the config ones) again
        tw.com.c_trec.rtmr.platform.event.DataPackReloadEvents.END.register((server, rm, ok) -> {
            if (ok) {
                LegacyMappings.reload(server);
                reprocessLoaded(server);
            }
        });
        LifecycleEvent.SERVER_STOPPED.register(server -> {
            world = null;
            active = false;
            synchronized (CHUNKS) {
                CHUNKS.clear();
                LOADED.clear();
            }
            ENTITIES.clear();
            LegacyCommands.stop();
        });
        ServerChunkEvents.CHUNK_LOAD.register((level, chunk) -> {
            if (!active) return;
            synchronized (CHUNKS) {
                CHUNKS.add(new Object[]{level.dimension(), chunk.getPos()});
                LOADED.computeIfAbsent(level.dimension(), k -> new it.unimi.dsi.fastutil.longs.LongOpenHashSet()).add(chunk.getPos().toLong());
            }
        });
        ServerChunkEvents.CHUNK_UNLOAD.register((level, chunk) -> {
            if (!active) return;
            synchronized (CHUNKS) {
                var s = LOADED.get(level.dimension());
                if (s != null) s.remove(chunk.getPos().toLong());
            }
        });
        ServerEntityEvents.ENTITY_LOAD.register((entity, level) -> {
            if (!active) return;
            if (entity instanceof LegacyPlaceholders.EntityLegacyPlaceholder || entity instanceof Container
                    || entity instanceof ItemFrame || entity instanceof ItemEntity
                    || (entity instanceof LivingEntity && !(entity instanceof Player))) {
                ENTITIES.add(entity);
            }
        });
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> server.execute(() -> {
            if (!active) return;
            ServerPlayer p = handler.getPlayer();
            restoreContainer(p.getInventory(), p.serverLevel());
            restoreContainer(p.getEnderChestInventory(), p.serverLevel());
        }));
        TickEvent.SERVER_POST.register(LegacyRestore::tick);
    }

    static boolean isActive() {
        return active;
    }

    /**
     * Mappings were reloaded / the same-name option was switched: every loaded chunk (and online player) is looked at
     * again, so the change takes effect without a restart. Stored placeholders of unloaded chunks follow when those
     * chunks load, or at once with {@code /rtm legacy restore}.
     */
    public static void reprocessLoaded(MinecraftServer server) {
        if (server == null || !active) return;
        int n = 0;
        synchronized (CHUNKS) {
            for (Map.Entry<ResourceKey<Level>, it.unimi.dsi.fastutil.longs.LongOpenHashSet> e : LOADED.entrySet()) {
                for (long l : e.getValue()) {
                    CHUNKS.add(new Object[]{e.getKey(), new ChunkPos(l)});
                    n++;
                }
            }
        }
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            restoreContainer(p.getInventory(), p.serverLevel());
            restoreContainer(p.getEnderChestInventory(), p.serverLevel());
        }
        RTMCore.LOGGER.info("[RTM legacy] {} loaded chunks queued for placeholder restore", n);
    }

    /** RTMConfig: Legacy/autoRestoreSameName changed */
    public static void onSameNameOptionChanged(boolean on) {
        MinecraftServer server = currentServer();
        if (on && server != null) server.execute(() -> reprocessLoaded(server));
    }

    private static MinecraftServer currentServer;

    private static MinecraftServer currentServer() {
        return currentServer;
    }

    /** the loaded chunks of a level (as the chunk events reported them) */
    static List<ChunkPos> loadedChunks(ServerLevel level) {
        List<ChunkPos> out = new ArrayList<>();
        synchronized (CHUNKS) {
            var s = LOADED.get(level.dimension());
            if (s != null) for (long l : s) out.add(new ChunkPos(l));
        }
        return out;
    }

    static int pendingChunks() {
        synchronized (CHUNKS) {
            return CHUNKS.size();
        }
    }

    private static void tick(MinecraftServer server) {
        currentServer = server;
        LegacyCommands.tick(server);
        if (!active) return;
        long end = System.nanoTime() + 20_000_000L;
        while (!ENTITIES.isEmpty() && System.nanoTime() < end) {
            Entity e = ENTITIES.poll();
            if (e.isRemoved() || !(e.level() instanceof ServerLevel level)) continue;
            try {
                restoreEntity(level, e);
            } catch (RuntimeException ex) {
                RTMCore.LOGGER.error("[RTM world conversion] restoring {} at {} failed", e, e.blockPosition(), ex);
            }
        }
        Object[] firstWaiting = null;
        List<Object[]> claimed = new ArrayList<>();
        while (System.nanoTime() < end) {
            Object[] job;
            synchronized (CHUNKS) {
                job = CHUNKS.poll();
            }
            if (job == null) break;
            if (job == firstWaiting) {
                // every chunk left waits for its neighbours: next tick
                synchronized (CHUNKS) {
                    CHUNKS.addFirst(job);
                }
                break;
            }
            @SuppressWarnings("unchecked")
            ServerLevel level = server.getLevel((ResourceKey<Level>) job[0]);
            ChunkPos cp = (ChunkPos) job[1];
            if (level == null || !level.hasChunk(cp.x, cp.z)) continue;
            if (LegacyCommands.claims(level, cp)) {
                claimed.add(job); // /rtm legacy restore does it first: looked at again after
                continue;
            }
            int attempt = job.length > 2 ? (Integer) job[2] : 0;
            Result result;
            try {
                result = restoreChunk(level, level.getChunk(cp.x, cp.z), end);
            } catch (RuntimeException ex) {
                result = Result.FAILED;
                RTMCore.LOGGER.error("[RTM world conversion] restoring chunk {} failed", cp, ex);
            }
            if (result == Result.WAIT) {
                // its neighbour chunks are loading (tickets): the others first, this one again later
                if (firstWaiting == null) firstWaiting = job;
                synchronized (CHUNKS) {
                    CHUNKS.addLast(job);
                }
                continue;
            }
            if (result == Result.MORE) {
                // the tick's time is used up in the middle of the chunk: the rest first thing next tick
                synchronized (CHUNKS) {
                    CHUNKS.addFirst(job);
                }
                break;
            }
            // restorable placeholders left (a failing entry): the chunk is looked at again a few times, never dropped
            // silently; /rtm legacy restore reprocesses it any time (it lists chunks by their live store entries)
            if (result == Result.FAILED) {
                if (attempt < MAX_ATTEMPTS) {
                    synchronized (CHUNKS) {
                        CHUNKS.add(new Object[]{job[0], cp, attempt + 1});
                    }
                } else {
                    RTMCore.LOGGER.warn("[RTM legacy] chunk {} still has restorable placeholders after {} attempts (see the errors above); "
                            + "/rtm legacy scan lists them, /rtm legacy restore retries", cp, attempt + 1);
                }
            }
        }
        if (!claimed.isEmpty()) {
            synchronized (CHUNKS) {
                CHUNKS.addAll(claimed);
            }
        }
    }

    /** retries of a chunk whose restore left restorable placeholders (each a later tick) */
    static final int MAX_ATTEMPTS = 3;

    // ================================================================== blocks

    /**
     * Restores what a loaded chunk holds: RTM placeholder blocks, placeholder items in containers, stored other-mod
     * placeholders, C&amp;B blocks to redo. Every block entity / entry is isolated: one that throws is logged and the rest
     * of the chunk still restores. Returns true when restorable placeholders were left behind by a failure (retry).
     */
    static boolean restoreChunk(ServerLevel level, LevelChunk chunk) {
        return restoreChunk(level, chunk, Long.MAX_VALUE) != Result.DONE;
    }

    /**
     * {@link #restoreChunk}: done, failed entries left (retry), stopped at the deadline with entries left (continue), or
     * waiting for neighbour chunks to load (later)
     */
    enum Result {DONE, FAILED, MORE, WAIT}

    /**
     * {@link #restoreChunk(ServerLevel, LevelChunk)}, the stored placeholders up to {@code deadline}
     * ({@link System#nanoTime}): a chunk with very many of them is restored over several ticks
     */
    static Result restoreChunk(ServerLevel level, LevelChunk chunk, long deadline) {
        boolean failed = false, more = false, wait = false;
        for (BlockEntity be : new ArrayList<>(chunk.getBlockEntities().values())) {
            try {
                if (be instanceof LegacyPlaceholders.TileEntityLegacyPlaceholder p) restoreBlock(level, p);
                else if (be instanceof Container c) restoreContainer(c, level);
            } catch (RuntimeException ex) {
                failed = true;
                RTMCore.LOGGER.error("[RTM world conversion] restoring {} at {} failed", be.getType(), be.getBlockPos(), ex);
            }
        }
        try {
            if (LegacyMappings.anyBlockRestore() && hasStoredPlaceholder(chunk)) {
                int[] r = restoreStoredCounting(level, chunk.getPos(), null, deadline);
                if (r[1] > 0) failed = true;
                if (r[2] == 1) more = true;
                if (r[2] == 2) wait = true;
            }
        } catch (RuntimeException ex) {
            failed = true;
            RTMCore.LOGGER.error("[RTM legacy] restoring the stored placeholders of chunk {} failed", chunk.getPos(), ex);
        }
        try {
            // Chisels & Bits blocks older restorers left empty or incomplete (only chunks the archive scan listed)
            LegacyChiselsAndBits.redoChunk(level, chunk.getPos());
        } catch (RuntimeException ex) {
            RTMCore.LOGGER.error("[RTM legacy] restoring Chisels & Bits blocks again in chunk {} failed", chunk.getPos(), ex);
        }
        return wait ? Result.WAIT : more ? Result.MORE : failed ? Result.FAILED : Result.DONE;
    }

    /** a placeholder block of other mods' content in the chunk? (palette check per section, no block iteration) */
    static boolean hasStoredPlaceholder(LevelChunk chunk) {
        for (LevelChunkSection s : chunk.getSections()) {
            if (s.hasOnlyAir()) continue;
            if (s.maybeHas(st -> st.is(LegacyPlaceholders.OTHER_BLOCK) || st.is(LegacyPlaceholders.OTHER_AIR))) return true;
        }
        return false;
    }

    /**
     * Restores the stored placeholders of a (loaded) chunk that a mapping / restorer / the same-name rule covers;
     * {@code namespace} (lower case) limits it to one old mod. Returns the number restored.
     */
    static int restoreStored(ServerLevel level, ChunkPos cp, String namespace) {
        return restoreStoredCounting(level, cp, namespace)[0];
    }

    /** {@link #restoreStoredCounting(ServerLevel, ChunkPos, String, long)} without a deadline */
    static int[] restoreStoredCounting(ServerLevel level, ChunkPos cp, String namespace) {
        return restoreStoredCounting(level, cp, namespace, Long.MAX_VALUE);
    }

    /**
     * {@link #restoreStored}: {restored, failed, more}. Each entry is isolated (an entry that throws is logged, the others
     * go on); "failed" = entries that threw or that a mapping covers ({@link LegacyMappings#wouldRestoreBlock}) but were
     * not restored. Those stay live store entries (only restored / replaced ones are archived), so the chunk is retried.
     * "more" = 1 when {@code deadline} ({@link System#nanoTime}) stopped it before the last entry: the rest are still
     * live entries, the caller looks at the chunk again later; 2 when nothing was done yet because neighbour chunks
     * the restore reads are still loading ({@link #sides}; only with a deadline, i.e. from a tick).
     * <p>
     * Entries without a tile entity that a plain mapping / the same-name rule covers ({@link LegacyMappings#plan}) are
     * restored with what is worked out once per old block for the chunk, and archived together at the end
     * ({@link LegacyPlaceholderStore#archiveRestored}); the result per block is what {@link LegacyMappings#restoreBlock}
     * does. The others go through it one by one.
     */
    static int[] restoreStoredCounting(ServerLevel level, ChunkPos cp, String namespace, long deadline) {
        storeChecks++;
        // old names repeat (the same String per palette entry): looked up once each
        Map<String, Boolean> may = new java.util.IdentityHashMap<>();
        Predicate<String> names = nm -> may.computeIfAbsent(nm, x -> (namespace == null || LegacyMappings.namespace(x).equals(namespace))
                && LegacyMappings.mayRestoreBlock(x));
        Map<String, LegacyMappings.Plan[]> plans = new java.util.IdentityHashMap<>();
        Map<LegacyMappings.Plan, LegacyPlaceholderStore.RestoredGroup> groups = new java.util.IdentityHashMap<>();
        List<LegacyPlaceholderStore.RestoredGroup> order = new ArrayList<>();
        LegacyWorld w = world(level);
        int n = 0, failed = 0, more = 0, k = 0;
        List<LegacyPlaceholderStore.Entry> entries = LegacyPlaceholderStore.chunkMatching(level, cp, names);
        int sides = deadline != Long.MAX_VALUE && !entries.isEmpty() ? sides(entries, plans) : 0;
        if (sides != 0 && level.hasChunk(cp.x, cp.z) && !neighboursLoaded(level, cp, sides)) {
            return new int[]{0, 0, 2};
        }
        try {
            for (LegacyPlaceholderStore.Entry e : entries) {
                if (k++ > 0 && System.nanoTime() > deadline) {
                    more = 1;
                    break;
                }
                LegacyMappings.Plan p = e.tileEntity() == null ? plan(plans, e) : null;
                if (p == LegacyMappings.NOT_NOW) continue;
                try {
                    if (p != null) {
                        BlockPos pos = e.pos();
                        level.removeBlockEntity(pos);
                        BlockState state = p.updateShape() ? Block.updateFromNeighbourShapes(p.state(), level, pos) : p.state();
                        LegacyPlaceholderStore.beginQuiet(); // archived with the others below, not as "replaced"
                        try {
                            level.setBlock(pos, state, Block.UPDATE_CLIENTS);
                        } finally {
                            LegacyPlaceholderStore.endQuiet();
                        }
                        LegacyPlaceholderStore.RestoredGroup g = groups.get(p);
                        if (g == null) {
                            g = new LegacyPlaceholderStore.RestoredGroup(e.name(), e.meta(), e.source(), p.reason(), new it.unimi.dsi.fastutil.ints.IntArrayList());
                            groups.put(p, g);
                            order.add(g);
                        }
                        g.blocks().add(LegacyPlaceholderStore.RestoredGroup.pack(pos));
                        n++;
                        mappedBlocks++;
                        if (logged++ < 20) RTMCore.LOGGER.info("[RTM legacy] restored {}:{} -> {} at {}", e.name(), e.meta(), p.to(), pos);
                        continue;
                    }
                    String to = LegacyMappings.restoreBlock(level, e);
                    if (to != null) {
                        n++;
                        mappedBlocks++;
                        if (w != null) w.stats.inc("restored block " + e.name() + " -> " + to);
                        if (logged++ < 20) RTMCore.LOGGER.info("[RTM legacy] restored {}:{} -> {} at {}", e.name(), e.meta(), to, e.pos());
                    } else if (LegacyMappings.wouldRestoreBlock(e) && LegacyPlaceholders.isPlaceholder(level.getBlockState(e.pos()))) {
                        failed++;
                        if (logged++ < 20) RTMCore.LOGGER.warn("[RTM legacy] {}:{} at {} has a mapping but was not restored", e.name(), e.meta(), e.pos());
                    }
                } catch (RuntimeException ex) {
                    failed++;
                    RTMCore.LOGGER.error("[RTM legacy] restoring {} at {} failed", e.name(), e.pos(), ex);
                }
            }
        } finally {
            if (n > 0 && deadline != Long.MAX_VALUE) keep(level, cp, sides);
            LegacyPlaceholderStore.archiveRestored(level, cp, order);
            if (w != null) {
                for (LegacyPlaceholderStore.RestoredGroup g : order) {
                    String to = g.reason().substring(g.reason().lastIndexOf(" -> ") + 4);
                    w.stats.add("restored block " + g.name() + " -> " + to, g.blocks().size());
                }
            }
        }
        return new int[]{n, failed, more};
    }

    /**
     * keeps a chunk loaded (FULL, not ticking) for a few seconds: the chunks next to restored placeholders, loaded off the
     * server thread before the restore reads them
     */
    static final net.minecraft.server.level.TicketType<ChunkPos> TICKET =
            net.minecraft.server.level.TicketType.create("rtm_legacy_restore", java.util.Comparator.comparingLong(ChunkPos::toLong), 200);

    /** loads the chunk off the server thread (ticket) unless it is loaded; true when it is loaded now */
    static boolean request(ServerLevel level, int cx, int cz) {
        if (level.hasChunk(cx, cz)) return true;
        ChunkPos p = new ChunkPos(cx, cz);
        level.getChunkSource().addRegionTicket(TICKET, p, 0, p);
        return false;
    }

    /**
     * The neighbour chunks restoring the entries reads, as WEST | EAST | NORTH | SOUTH. A block restored by a plain
     * mapping updates its shape from the blocks next to it; the others are placed with block updates, and a block
     * entity marked changed (a mod may do that later, e.g. Chisels &amp; Bits once its bits are synced) updates the
     * comparators up to two blocks away (Level#updateNeighbourForOutputSignal). Unloaded, those reads load the chunk on
     * the server thread, one at a time, and that can hang the server for good: while it waits for the chunk, the light
     * engine may be waiting on the server thread (CB Multipart reads block entities while lighting). Entries not
     * restored now read nothing.
     */
    private static int sides(List<LegacyPlaceholderStore.Entry> entries, Map<String, LegacyMappings.Plan[]> plans) {
        int sides = 0;
        for (LegacyPlaceholderStore.Entry en : entries) {
            int x = en.pos().getX() & 15, z = en.pos().getZ() & 15;
            if (x > 1 && x < 14 && z > 1 && z < 14) continue;
            LegacyMappings.Plan p = en.tileEntity() == null ? plan(plans, en) : null;
            if (p == LegacyMappings.NOT_NOW) continue;
            int reach = p != null ? 1 : 2;
            if (x < reach) sides |= WEST;
            if (x > 15 - reach) sides |= EAST;
            if (z < reach) sides |= NORTH;
            if (z > 15 - reach) sides |= SOUTH;
            if (sides == ALL_SIDES) break;
        }
        return sides;
    }

    static final int WEST = 1, EAST = 2, NORTH = 4, SOUTH = 8, ALL_SIDES = WEST | EAST | NORTH | SOUTH;

    /**
     * Requests the neighbour chunks in {@code sides} ({@link #sides}), loaded off the server thread; false while one of
     * them is still loading (the chunk itself is kept loaded meanwhile).
     */
    static boolean neighboursLoaded(ServerLevel level, ChunkPos cp, int sides) {
        boolean ok = ((sides & WEST) == 0 || request(level, cp.x - 1, cp.z)) & ((sides & EAST) == 0 || request(level, cp.x + 1, cp.z))
                & ((sides & NORTH) == 0 || request(level, cp.x, cp.z - 1)) & ((sides & SOUTH) == 0 || request(level, cp.x, cp.z + 1));
        if (!ok) level.getChunkSource().addRegionTicket(TICKET, cp, 0, cp);
        return ok;
    }

    /**
     * Keeps a chunk where blocks were restored, and the neighbours they read ({@link #sides}), loaded for the ticket's
     * lifespan: mods finish restored block entities a little later on the server thread (Chisels &amp; Bits syncs its
     * bits asynchronously, then marks the block entity changed), which must not find those chunks unloaded.
     */
    static void keep(ServerLevel level, ChunkPos cp, int sides) {
        net.minecraft.server.level.ServerChunkCache cache = level.getChunkSource();
        cache.addRegionTicket(TICKET, cp, 0, cp);
        if ((sides & WEST) != 0) keep(cache, cp.x - 1, cp.z);
        if ((sides & EAST) != 0) keep(cache, cp.x + 1, cp.z);
        if ((sides & NORTH) != 0) keep(cache, cp.x, cp.z - 1);
        if ((sides & SOUTH) != 0) keep(cache, cp.x, cp.z + 1);
    }

    private static void keep(net.minecraft.server.level.ServerChunkCache cache, int cx, int cz) {
        ChunkPos p = new ChunkPos(cx, cz);
        cache.addRegionTicket(TICKET, p, 0, p);
    }

    /** {@link LegacyMappings#plan} of an entry, worked out once per old name / meta (0..15) */
    private static LegacyMappings.Plan plan(Map<String, LegacyMappings.Plan[]> plans, LegacyPlaceholderStore.Entry e) {
        int meta = e.meta();
        if (meta < 0 || meta > 15) return LegacyMappings.plan(e.name(), meta, e.source());
        LegacyMappings.Plan[] a = plans.computeIfAbsent(e.name(), x -> new LegacyMappings.Plan[16]);
        LegacyMappings.Plan p = a[meta];
        if (p == null) {
            p = LegacyMappings.plan(e.name(), meta, e.source());
            // null (per entry) is remembered as such
            a[meta] = p == null ? PER_ENTRY : p;
        }
        return p == PER_ENTRY ? null : p;
    }

    private static final LegacyMappings.Plan PER_ENTRY = new LegacyMappings.Plan(null, false, null, null);

    /** an RTM block placeholder whose block exists now: the block and its converted tile entity */
    static boolean restoreBlock(ServerLevel level, LegacyPlaceholders.TileEntityLegacyPlaceholder p) {
        LegacyWorld w = world(level);
        CompoundTag legacy = p.getLegacyData();
        String name = legacy.getString(LegacyConverter.PLACEHOLDER_KEY_NAME);
        if (w == null || !LegacyIds.isRtmName(name)) return false;
        boolean k = w.is1710();
        String portName = LegacyIds.blockName(name, k);
        if (portName == null || LegacyIds.DROP.equals(portName)) return false;
        int meta = legacy.getInt("Meta");
        BlockState state = LegacyIds.blockState(portName, name, meta, k);
        CompoundTag te = null;
        if (legacy.contains("TileEntity", Tag.TAG_COMPOUND)) {
            CompoundTag old = legacy.getCompound("TileEntity");
            String key = LegacyIds.rtmTileKey(old.getString("id"), k);
            if (key == null) return false; // a tile entity the port does not know (yet): keep the original data
            te = LegacyNbt.tileEntity(old, key, name, meta, w, version(w));
        }
        BlockPos pos = p.getBlockPos();
        level.removeBlockEntity(pos);
        level.setBlock(pos, state, Block.UPDATE_CLIENTS);
        if (te != null) {
            BlockEntity be = level.getBlockEntity(pos);
            if (be != null) {
                te.putInt("x", pos.getX());
                te.putInt("y", pos.getY());
                te.putInt("z", pos.getZ());
                be.load(te);
                be.setChanged();
            }
        }
        restored(w, "block " + name + " -> " + portName, pos);
        return true;
    }

    // ================================================================== entities

    private static void restoreEntity(ServerLevel level, Entity e) {
        if (e instanceof LegacyPlaceholders.EntityLegacyPlaceholder p) {
            if (!restorePlaceholderEntity(level, p)) restoreOtherEntity(level, p);
        } else if (e instanceof Container c) {
            restoreContainer(c, level);
        } else if (e instanceof ItemFrame f) {
            ItemStack r = restoreStack(f.getItem(), level);
            if (r != null) f.setItem(r, false);
        } else if (e instanceof ItemEntity i) {
            ItemStack r = restoreStack(i.getItem(), level);
            if (r != null) i.setItem(r);
        } else if (e instanceof LivingEntity l) {
            for (EquipmentSlot slot : EquipmentSlot.values()) {
                ItemStack r = restoreStack(l.getItemBySlot(slot), level);
                if (r != null) l.setItemSlot(slot, r);
            }
        }
    }

    /** a placeholder entity of another mod (mapping / restorer): the new entity replaces it */
    private static boolean restoreOtherEntity(ServerLevel level, LegacyPlaceholders.EntityLegacyPlaceholder p) {
        if (LegacyIds.isRtmEntity(p.getLegacyData().getString(LegacyConverter.PLACEHOLDER_KEY_NAME), world(level) != null && world(level).is1710())) {
            return false;
        }
        Entity e = LegacyMappings.restoreEntity(level, p);
        if (e == null) return false;
        p.discard();
        if (!level.addFreshEntity(e)) return false;
        if (logged++ < 20) RTMCore.LOGGER.info("[RTM legacy] restored entity {} -> {}", p.getLegacyData().getString("Name"), e);
        return true;
    }

    /** an RTM entity placeholder whose entity exists now: the converted entity (same UUID) replaces it */
    static boolean restorePlaceholderEntity(ServerLevel level, LegacyPlaceholders.EntityLegacyPlaceholder p) {
        LegacyWorld w = world(level);
        CompoundTag legacy = p.getLegacyData();
        String id = legacy.getString(LegacyConverter.PLACEHOLDER_KEY_NAME);
        if (w == null || !legacy.contains("Entity", Tag.TAG_COMPOUND)) return false;
        boolean k = w.is1710();
        if (!LegacyIds.isRtmEntity(id, k)) return false;
        CompoundTag old = legacy.getCompound("Entity");
        String target;
        if (k && (id.equals("RTM.RTM.E.Train") || id.equals("RTM.E.Train"))) {
            target = LegacyNbt.trainEntityId(old.contains("trainName") ? old.getString("trainName") : old.getString("ModelName"));
        } else {
            target = LegacyIds.entityId(id, k);
        }
        if (target == null) return false;
        if (LegacyIds.DROP.equals(target)) {
            p.discard();
            restored(w, "entity " + id + " -> dropped", p.blockPosition());
            return true;
        }
        CompoundTag c = LegacyNbt.entity(old, target, w, version(w));
        if (target.equals("rtm:bullet")) LegacyConverter.bulletLanding(c, Map.of(), w);
        Entity e = EntityType.loadEntityRecursive(c, level, x -> x);
        if (e == null) return false;
        p.discard(); // same UUID: the placeholder leaves the entity manager first
        if (!level.addWithUUID(e)) {
            RTMCore.LOGGER.warn("[RTM world conversion] restored {} at {} could not be added", target, e.blockPosition());
            return false;
        }
        restored(w, "entity " + id + " -> " + target, e.blockPosition());
        return true;
    }

    // ================================================================== items

    static void restoreContainer(Container c, ServerLevel level) {
        boolean changed = false;
        for (int i = 0; i < c.getContainerSize(); i++) {
            ItemStack r = restoreStack(c.getItem(i), level);
            if (r != null) {
                c.setItem(i, r);
                changed = true;
            }
        }
        if (changed) c.setChanged();
    }

    /** the restored stack of a placeholder item stack, or null (not a placeholder / nothing to restore yet) */
    public static ItemStack restoreStack(ItemStack stack, Level level) {
        if (stack.isEmpty() || !stack.hasTag()) return null;
        if (!stack.is(LegacyPlaceholders.ITEM)) return LegacyChiselsAndBits.fixBrokenItem(stack); // 0.0.20-alpha C&B items

        CompoundTag mapped = LegacyConverter.mappedStack(stack.getTag(), stack.getCount());
        if (mapped != null) return ItemStack.of(mapped);
        LegacyWorld w = level instanceof ServerLevel sl ? world(sl) : null;
        CompoundTag legacy = stack.getTag().getCompound(LegacyConverter.PLACEHOLDER_KEY);
        String name = legacy.getString(LegacyConverter.PLACEHOLDER_KEY_NAME);
        if (w != null && LegacyIds.isRtmName(name)) {
            CompoundTag tag = legacy.contains("Tag", Tag.TAG_COMPOUND) ? legacy.getCompound("Tag") : null;
            if (LegacyNbt.rtmItem(name, legacy.getInt("Meta"), tag, w) != null) {
                CompoundTag old = new CompoundTag();
                old.putString("id", name);
                old.putByte("Count", (byte) stack.getCount());
                old.putShort("Damage", (short) legacy.getInt("Meta"));
                if (tag != null) old.put("tag", tag.copy());
                CompoundTag c = LegacyNbt.modernStack(old, w, version(w), false);
                if (c != null && !c.getString("id").equals(BuiltInRegistries.ITEM.getKey(LegacyPlaceholders.ITEM).toString())) {
                    ItemStack r = ItemStack.of(c);
                    if (!r.isEmpty()) {
                        restored(w, "item " + name + ":" + legacy.getInt("Meta") + " -> " + c.getString("id"), null);
                        return r;
                    }
                }
            }
        }
        for (Function<ItemStack, ItemStack> f : ITEM_RESTORERS) {
            ItemStack r = f.apply(stack);
            if (r != null && !r.isEmpty()) return r;
        }
        // other mods' items: json mappings / same-name option
        if (level instanceof ServerLevel sl && (w == null || !LegacyIds.isRtmName(name))) {
            ItemStack r = LegacyMappings.restoreStack(stack, sl);
            if (r != null) {
                if (w != null) w.stats.inc("restored item " + name + ":" + legacy.getInt("Meta") + " -> " + BuiltInRegistries.ITEM.getKey(r.getItem()));
                return r;
            }
        }
        return null;
    }

    /** dev check (world tests): placeholder stacks of RTM items as an earlier converter wrote them restore to the item */
    static void selfCheck(ServerLevel level) {
        LegacyWorld w = world(level);
        if (w == null) return;
        String[][] cases = w.is1710()
                ? new String[][]{{"RTM:handgun", "0", "rtm:handgun"}, {"RTM:itemVehicle", "1", "rtm:vehicle_ship"}, {"RTM:installedObject", "24", null}}
                : new String[][]{{"rtm:handgun", "0", "rtm:handgun"}, {"rtm:item_vehicle", "1", "rtm:vehicle_ship"}, {"rtm:no_such_item", "0", null}};
        for (String[] c : cases) {
            CompoundTag legacy = new CompoundTag();
            legacy.putString(LegacyConverter.PLACEHOLDER_KEY_NAME, c[0]);
            legacy.putInt("Meta", Integer.parseInt(c[1]));
            legacy.putString("Source", w.source.name);
            ItemStack s = new ItemStack(LegacyPlaceholders.ITEM, 2);
            s.getOrCreateTag().put(LegacyConverter.PLACEHOLDER_KEY, legacy);
            ItemStack r = restoreStack(s, level);
            String got = r == null ? null : BuiltInRegistries.ITEM.getKey(r.getItem()) + (r.getCount() == 2 ? "" : " x" + r.getCount());
            boolean ok = c[2] == null ? got == null : c[2].equals(got);
            RTMCore.LOGGER.info("[worldtest] restore item {}:{} -> {}: {}", c[0], c[1], got, ok ? "PASS" : "FAIL (expected " + c[2] + ")");
        }
    }

    // ================================================================== helpers

    private static LegacyWorld world(ServerLevel level) {
        LegacyWorld w = world;
        if (w != null) return w;
        w = LegacyWorld.forRoot(level.getServer().getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize());
        return w.isLegacy() ? w : null;
    }

    /** the data version the old data was converted from (chunks: 1.7.10 none = -1, 1.12.2 = 1343) */
    private static int version(LegacyWorld w) {
        return w.is1710() ? -1 : 1343;
    }

    private static void restored(LegacyWorld w, String what, BlockPos pos) {
        w.stats.inc("restored " + what);
        if (logged++ < 20) {
            RTMCore.LOGGER.info("[RTM world conversion] restored placeholder: {}{}", what, pos != null ? " at " + pos : "");
        }
    }
}
