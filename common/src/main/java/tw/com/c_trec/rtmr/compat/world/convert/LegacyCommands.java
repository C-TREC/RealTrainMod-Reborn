package tw.com.c_trec.rtmr.compat.world.convert;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import jp.ngt.rtm.RTMCore;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.storage.LevelResource;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.function.Consumer;

/**
 * {@code /rtm legacy} (level 2):
 * <ul>
 *   <li>{@code scan}: remaining placeholders by original mod / id from the placeholder store (no chunk is loaded), and
 *       what restores each now; the full list goes to {@code <world>/rtm_legacy/scan.tsv};</li>
 *   <li>{@code restore [modid]}: restores the stored placeholders that a mapping covers in every region: backs up the
 *       affected region files and placeholder store files to {@code <world>/rtm_legacy/backup/<time>/} first, then
 *       loads those chunks a few per tick;</li>
 *   <li>{@code redo chiselsandbits}: Chisels &amp; Bits blocks that 0.0.20-alpha restored with wrong data (C&amp;B emptied them)
 *       are restored again from the archived originals in every region (backup first, like restore); the same happens
 *       automatically when their chunks load;</li>
 *   <li>{@code reload}: re-reads config/rtm.cfg and the mappings (config + data), then the loaded chunks again.</li>
 * </ul>
 */
public final class LegacyCommands {
    /** restore / redo rewrite many chunks of the world: owners only, not command blocks */
    public static final int PERMISSION_LEVEL = 4;
    private static final Set<String> SCANNED_NAMESPACES = new TreeSet<>();
    private static RestoreJob job;

    private LegacyCommands() {
    }

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        SuggestionProvider<CommandSourceStack> mods = (ctx, b) -> SharedSuggestionProvider.suggest(namespaces(), b);
        dispatcher.register(Commands.literal("rtm")
                .then(Commands.literal("legacy")
                        .requires(source -> source.hasPermission(PERMISSION_LEVEL))
                        .then(Commands.literal("scan").executes(LegacyCommands::scan))
                        .then(Commands.literal("restore")
                                .executes(ctx -> restore(ctx, null))
                                .then(Commands.argument("modid", StringArgumentType.word()).suggests(mods)
                                        .executes(ctx -> restore(ctx, StringArgumentType.getString(ctx, "modid")))))
                        .then(Commands.literal("redo")
                                .then(Commands.literal("chiselsandbits").executes(LegacyCommands::redoChiselsAndBits)))
                        .then(Commands.literal("reload").executes(LegacyCommands::reload))));
    }

    /** old mod namespaces for tab completion: those with a mapping / restorer, and those the last scan found */
    static List<String> namespaces() {
        Set<String> out = new TreeSet<>(LegacyMappings.mappedNamespaces());
        synchronized (SCANNED_NAMESPACES) {
            out.addAll(SCANNED_NAMESPACES);
        }
        return new ArrayList<>(out);
    }

    private static void say(CommandSourceStack src, String s) {
        src.sendSuccess(() -> Component.literal(s), false);
    }

    // ================================================================== reload

    private static int reload(CommandContext<CommandSourceStack> ctx) {
        CommandSourceStack src = ctx.getSource();
        jp.ngt.rtm.RTMConfig.cfg.load();
        jp.ngt.rtm.RTMConfig.syncConfig();
        for (String line : LegacyMappings.reload(src.getServer())) say(src, line);
        say(src, "autoRestoreSameName = " + jp.ngt.rtm.RTMConfig.autoRestoreSameName);
        LegacyRestore.reprocessLoaded(src.getServer());
        return 1;
    }

    // ================================================================== scan

    /** counts per old name@meta (+ source) of a world's store; runs off the server thread */
    static final class ScanResult {
        /** by {@code name@meta<tab>source} */
        final Map<String, Found> byId = new TreeMap<>();
        long total, chunks;
    }

    /** {@code left}: how many of the {@code count} blocks nothing restores now, {@code dimension} and {@code first}: the place of one of these, or null */
    record Found(String name, int meta, String source, long count, long left, ResourceLocation dimension, BlockPos first) {
        private static Found of(LegacyPlaceholderStore.Entry entry, ResourceLocation dimension) {
            boolean isLeft = !LegacyMappings.wouldRestoreBlock(entry);
            return new Found(entry.name(), entry.meta(), entry.source(), 1L, isLeft ? 1L : 0L, isLeft ? dimension : null, isLeft ? entry.pos() : null);
        }

        private Found with(Found other) {
            Found place = this.first == null ? other : this;
            return new Found(this.name, this.meta, this.source, this.count + other.count, this.left + other.left, place.dimension, place.first);
        }
    }

    static ScanResult scanStore(Path root) throws IOException {
        ScanResult r = new ScanResult();
        LegacyPlaceholderStore.visitAll(root, (dim, cx, cz, data) -> {
            List<LegacyPlaceholderStore.Entry> es = LegacyPlaceholderStore.decode(data, cx, cz);
            if (es.isEmpty()) return;
            r.chunks++;
            for (LegacyPlaceholderStore.Entry e : es) {
                r.byId.merge(e.name() + "@" + e.meta() + "\t" + e.source(), Found.of(e, dim.location()), Found::with);
                r.total++;
            }
        });
        return r;
    }

    private static int scan(CommandContext<CommandSourceStack> ctx) {
        CommandSourceStack src = ctx.getSource();
        MinecraftServer server = src.getServer();
        Path root = server.getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize();
        LegacyPlaceholderStore.saveAll();
        say(src, "[RTM legacy] scanning the placeholder store...");
        Thread t = new Thread(() -> {
            try {
                ScanResult r = scanStore(root);
                server.execute(() -> report(src, server, root, r));
            } catch (IOException | RuntimeException e) {
                RTMCore.LOGGER.error("[RTM legacy] scan failed", e);
                server.execute(() -> src.sendFailure(Component.literal("[RTM legacy] scan failed: " + e)));
            }
        }, "RTM legacy scan");
        t.setDaemon(true);
        t.start();
        return 1;
    }

    static List<String> reportLines(ScanResult r, Path root) {
        List<String> lines = new ArrayList<>();
        Map<String, long[]> perNs = new TreeMap<>(); // ns -> {total, restorable}
        List<String> tsv = new ArrayList<>();
        tsv.add("name\tmeta\tsource\tcount\trestored_by");
        List<Object[]> top = new ArrayList<>();
        for (Found found : r.byId.values()) {
            String name = found.name;
            String by = LegacyMappings.describe(LegacyMappings.Kind.BLOCK, name, found.meta, found.source);
            long n = found.count;
            long[] ns = perNs.computeIfAbsent(LegacyMappings.namespace(name), x -> new long[2]);
            ns[0] += n;
            if (by != null) ns[1] += n;
            tsv.add(name + "\t" + found.meta + "\t" + found.source + "\t" + n + "\t" + (by == null ? "" : by));
            top.add(new Object[]{n, name + "@" + found.meta + " x" + n + (by == null ? "" : " -> " + by)});
        }
        synchronized (SCANNED_NAMESPACES) {
            SCANNED_NAMESPACES.clear();
            SCANNED_NAMESPACES.addAll(perNs.keySet());
        }
        long restorable = perNs.values().stream().mapToLong(a -> a[1]).sum();
        lines.add(String.format("[RTM legacy] stored placeholder blocks: %d in %d chunks, %d restorable now", r.total, r.chunks, restorable));
        perNs.forEach((ns, a) -> lines.add(String.format("  %s: %d (%d restorable)", ns, a[0], a[1])));
        top.sort((a, b) -> Long.compare((Long) b[0], (Long) a[0]));
        if (!top.isEmpty()) lines.add("  most common:");
        for (int i = 0; i < Math.min(12, top.size()); i++) lines.add("    " + top.get(i)[1]);
        try {
            Path f = root.resolve("rtm_legacy/scan.tsv");
            Files.createDirectories(f.getParent());
            Files.write(f, tsv);
            lines.add("  full list: " + root.relativize(f).toString().replace('\\', '/'));
        } catch (IOException e) {
            RTMCore.LOGGER.error("[RTM legacy] cannot write scan.tsv", e);
        }
        try {
            LegacyRemainingBlocks.Result left = LegacyRemainingBlocks.write(r);
            if (left.empty() > 0) {
                lines.add(String.format("  %d blocks to fill in (%d new): config/%s/%s", left.empty(), left.added(), LegacyMappings.DIR, LegacyRemainingBlocks.FILE));
            }
        } catch (IOException e) {
            RTMCore.LOGGER.error("[RTM legacy] cannot write {}", LegacyRemainingBlocks.file(), e);
            lines.add("  the list of blocks to fill in was not changed: " + e.getMessage());
        }
        return lines;
    }

    private static void report(CommandSourceStack src, MinecraftServer server, Path root, ScanResult r) {
        for (String line : reportLines(r, root)) say(src, line);
        // RTM's own placeholders (block entities / entities) live in the chunks: only the loaded ones are counted
        int blocks = 0, entities = 0;
        for (ServerLevel level : server.getAllLevels()) {
            for (Entity e : level.getAllEntities()) if (e instanceof LegacyPlaceholders.EntityLegacyPlaceholder) entities++;
            for (ChunkPos cp : LegacyRestore.loadedChunks(level)) {
                LevelChunk c = level.getChunkSource().getChunkNow(cp.x, cp.z);
                if (c == null) continue;
                for (BlockEntity be : c.getBlockEntities().values()) if (be instanceof LegacyPlaceholders.TileEntityLegacyPlaceholder) blocks++;
            }
        }
        say(src, String.format("  loaded chunks: %d RTM placeholder block entities, %d placeholder entities", blocks, entities));
    }

    // ================================================================== restore

    static final class RestoreJob {
        final CommandSourceStack src;
        final String namespace;
        final Deque<Object[]> chunks = new ArrayDeque<>();
        /** chunks whose neighbour chunks are loading (LegacyRestore#sides), done before the next ones */
        final Deque<Object[]> waiting = new ArrayDeque<>();
        int restored, total;
        Path backup;
        boolean started;
        Consumer<RestoreJob> onDone;
        /** per chunk work (null: the stored placeholders, {@link LegacyRestore#restoreStored}) */
        java.util.function.BiFunction<ServerLevel, ChunkPos, Integer> action;
        /** the chunks not done yet, per dimension: the chunk-load restore leaves them to the job ({@link #claims}) */
        final java.util.Map<ResourceKey<Level>, it.unimi.dsi.fastutil.longs.LongOpenHashSet> claimed = new java.util.HashMap<>();

        RestoreJob(CommandSourceStack src, String namespace) {
            this.src = src;
            this.namespace = namespace;
        }
    }

    private static int restore(CommandContext<CommandSourceStack> ctx, String modid) {
        CommandSourceStack src = ctx.getSource();
        if (job != null) {
            src.sendFailure(Component.literal("[RTM legacy] a restore is already running (" + (job.chunks.size() + job.waiting.size()) + " chunks left)"));
            return 0;
        }
        start(src, modid == null ? null : modid.toLowerCase(Locale.ROOT));
        return 1;
    }

    /** {@code /rtm legacy redo chiselsandbits}: the chunks with C&amp;B blocks 0.0.20-alpha emptied, backup first */
    private static int redoChiselsAndBits(CommandContext<CommandSourceStack> ctx) {
        CommandSourceStack src = ctx.getSource();
        if (job != null) {
            src.sendFailure(Component.literal("[RTM legacy] a restore is already running (" + (job.chunks.size() + job.waiting.size()) + " chunks left)"));
            return 0;
        }
        if (!LegacyChiselsAndBits.isEnabled()) {
            src.sendFailure(Component.literal("[RTM legacy] Chisels & Bits is not installed"));
            return 0;
        }
        List<Object[]> chunks = LegacyChiselsAndBits.redoChunks();
        if (chunks == null) {
            src.sendFailure(Component.literal("[RTM legacy] the placeholder archives are still being read, try again in a moment"));
            return 0;
        }
        startRedo(src, chunks);
        return 1;
    }

    /** starts the C&amp;B redo over the given chunks */
    private static void startRedo(CommandSourceStack src, List<Object[]> chunks) {
        MinecraftServer server = src.getServer();
        RestoreJob j = new RestoreJob(src, LegacyChiselsAndBits.MODID);
        int before = LegacyChiselsAndBits.redoneTotal;
        j.onDone = r -> {
            // the chunk-load hook may have handled some of the chunks the job loaded: count all of them
            say(src, "[RTM legacy] Chisels & Bits blocks restored again: " + (LegacyChiselsAndBits.redoneTotal - before)
                    + " (archive: Redo = result per block)");
            LegacyChiselsAndBits.logUnknownSummary();
        };
        j.action = LegacyChiselsAndBits::redoChunk;
        j.chunks.addAll(chunks);
        job = j;
        say(src, "[RTM legacy] Chisels & Bits blocks to restore again / check (restored by older versions): " + chunks.size() + " chunks");
        backupAndBegin(server, server.getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize(), j);
    }

    /** starts a restore: collect chunks off-thread, back up, then restore over the next ticks */
    private static void start(CommandSourceStack src, String ns) {
        MinecraftServer server = src.getServer();
        Path root = server.getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize();
        RestoreJob j = new RestoreJob(src, ns);
        job = j;
        LegacyPlaceholderStore.saveAll();
        say(src, "[RTM legacy] looking for restorable placeholders" + (ns == null ? "" : " of " + ns) + "...");
        Thread t = new Thread(() -> {
            try {
                Set<String> seen = new LinkedHashSet<>();
                LegacyPlaceholderStore.visitAll(root, (dim, cx, cz, data) -> {
                    var pal = data.getList("Palette", net.minecraft.nbt.Tag.TAG_COMPOUND);
                    boolean[] restorable = new boolean[pal.size()];
                    boolean any = false;
                    for (int i = 0; i < pal.size(); i++) {
                        String n = pal.getCompound(i).getString("Name");
                        if ((ns == null || LegacyMappings.namespace(n).equals(ns)) && LegacyMappings.mayRestoreBlock(n)) {
                            restorable[i] = any = true;
                        }
                    }
                    // the palette keeps the names of archived (already restored / replaced) entries: only chunks with
                    // a placeholder still stored under a restorable name are restored (and backed up)
                    if (any && LegacyPlaceholderStore.hasLiveEntry(data, cx, cz, p -> p < restorable.length && restorable[p], LegacyMappings::wouldRestoreBlock)
                            && seen.add(dim.location() + " " + cx + " " + cz)) {
                        j.chunks.add(new Object[]{dim, new ChunkPos(cx, cz)});
                    }
                });
                server.execute(() -> backupAndBegin(server, root, j));
            } catch (IOException | RuntimeException e) {
                RTMCore.LOGGER.error("[RTM legacy] restore failed", e);
                server.execute(() -> {
                    src.sendFailure(Component.literal("[RTM legacy] restore failed: " + e));
                    job = null;
                });
            }
        }, "RTM legacy restore");
        t.setDaemon(true);
        t.start();
    }

    private static void backupAndBegin(MinecraftServer server, Path root, RestoreJob j) {
        if (j.chunks.isEmpty()) {
            say(j.src, "[RTM legacy] nothing to restore (no stored placeholder has an installed mapping)");
            finish(j);
            return;
        }
        for (Object[] c : j.chunks) {
            @SuppressWarnings("unchecked")
            ResourceKey<Level> dim = (ResourceKey<Level>) c[0];
            j.claimed.computeIfAbsent(dim, d -> new it.unimi.dsi.fastutil.longs.LongOpenHashSet()).add(((ChunkPos) c[1]).toLong());
        }
        // the region files on disk must hold the current chunks before they are copied
        server.saveAllChunks(true, true, false);
        LegacyPlaceholderStore.saveAll();
        Path dir = root.resolve("rtm_legacy/backup").resolve(LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss")));
        Set<String> regions = new LinkedHashSet<>();
        int copied = 0;
        try {
            for (Object[] c : j.chunks) {
                @SuppressWarnings("unchecked")
                ResourceKey<Level> dim = (ResourceKey<Level>) c[0];
                ChunkPos cp = (ChunkPos) c[1];
                if (!regions.add(dim.location() + " " + cp.getRegionX() + " " + cp.getRegionZ())) continue;
                Path dimDir = DimensionType.getStorageFolder(dim, root);
                String mca = "r." + cp.getRegionX() + "." + cp.getRegionZ() + ".mca";
                Path rel = root.relativize(dimDir.resolve("region").resolve(mca));
                copied += copy(root.resolve(rel), dir.resolve(rel));
                Path store = LegacyPlaceholderStore.file(root, dim, cp.getRegionX(), cp.getRegionZ());
                copied += copy(store, dir.resolve(root.relativize(store)));
            }
        } catch (IOException e) {
            RTMCore.LOGGER.error("[RTM legacy] backup to {} failed: restore cancelled", dir, e);
            j.src.sendFailure(Component.literal("[RTM legacy] backup failed, nothing restored: " + e));
            finish(j);
            return;
        }
        j.backup = dir;
        j.total = j.chunks.size();
        // region by region, row by row: neighbouring chunks are restored close together (their loaded neighbours are reused)
        List<Object[]> sorted = new ArrayList<>(j.chunks);
        sorted.sort(java.util.Comparator.<Object[], String>comparing(c -> ((ResourceKey<?>) c[0]).location().toString())
                .thenComparingInt(c -> ((ChunkPos) c[1]).getRegionX())
                .thenComparingInt(c -> ((ChunkPos) c[1]).getRegionZ())
                .thenComparingInt(c -> ((ChunkPos) c[1]).z)
                .thenComparingInt(c -> ((ChunkPos) c[1]).x));
        j.chunks.clear();
        j.chunks.addAll(sorted);
        j.started = true;
        say(j.src, String.format("[RTM legacy] backup of %d files (%d regions) in %s; restoring %d chunks...",
                copied, regions.size(), root.relativize(dir).toString().replace('\\', '/'), j.total));
    }

    private static int copy(Path from, Path to) throws IOException {
        if (!Files.isRegularFile(from)) return 0;
        Files.createDirectories(to.getParent());
        Files.copy(from, to, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.COPY_ATTRIBUTES);
        return 1;
    }

    /** chunks of a running restore requested ahead of the one being restored; also the most chunks waiting at once */
    private static final int PREFETCH = 24;

    private static final int DONE = 0, MORE = 1, WAIT = 2, LOADING = 3;

    /** called every server tick (LegacyRestore): a few chunks of the running restore */
    static void tick(MinecraftServer server) {
        RestoreJob j = job;
        if (j == null || !j.started) return;
        long end = System.nanoTime() + 25_000_000L;
        // the next chunks load off the server thread meanwhile (tickets; the list is in region / row order)
        int ahead = 0;
        for (Object[] c : j.chunks) {
            if (ahead++ >= PREFETCH) break;
            @SuppressWarnings("unchecked")
            ServerLevel level = server.getLevel((ResourceKey<Level>) c[0]);
            if (level != null) LegacyRestore.request(level, ((ChunkPos) c[1]).x, ((ChunkPos) c[1]).z);
        }
        boolean more = false;
        // first the chunks waiting for their neighbours (requested, kept loaded meanwhile), once each
        for (int n = j.waiting.size(); n > 0 && !more && System.nanoTime() < end; n--) {
            Object[] c = j.waiting.poll();
            int s = step(server, j, c, end);
            if (s == MORE) {
                j.waiting.addFirst(c);
                more = true;
            } else if (s != DONE) {
                j.waiting.addLast(c);
            }
        }
        // then the next chunks, while only a few wait (a waiting chunk is not left behind to unload)
        while (!more && !j.chunks.isEmpty() && j.waiting.size() < PREFETCH && System.nanoTime() < end) {
            Object[] c = j.chunks.poll();
            int s = step(server, j, c, end);
            if (s == MORE) {
                // the tick's time is used up in the middle of the chunk: the rest next tick
                j.chunks.addFirst(c);
                more = true;
            } else if (s == LOADING) {
                // still loading (requested ahead above, off the server thread; never loaded here: see
                // LegacyRestore#sides): next tick. Not skipped, or every chunk of the job gets requested at once
                j.chunks.addFirst(c);
                break;
            } else if (s == WAIT) {
                j.waiting.addLast(c);
            }
        }
        if (j.chunks.isEmpty() && j.waiting.isEmpty()) {
            LegacyPlaceholderStore.saveAll();
            say(j.src, String.format("[RTM legacy] restore done: %d placeholder blocks restored in %d chunks (backup: %s)",
                    j.restored, j.total, j.backup.getFileName()));
            if (j.action == null) LegacyChiselsAndBits.logUnknownSummary();
            finish(j);
        }
    }

    /** one chunk of the job: DONE, MORE (time used up, rest next tick), WAIT (neighbour chunks loading), LOADING */
    private static int step(MinecraftServer server, RestoreJob j, Object[] c, long end) {
        @SuppressWarnings("unchecked")
        ServerLevel level = server.getLevel((ResourceKey<Level>) c[0]);
        if (level == null) return DONE;
        ChunkPos cp = (ChunkPos) c[1];
        try {
            if (!LegacyRestore.request(level, cp.x, cp.z)) return LOADING;
            if (j.action != null) {
                // redoes Chisels & Bits block entities: they read the chunks around later (LegacyRestore#keep)
                if (!LegacyRestore.neighboursLoaded(level, cp, LegacyRestore.ALL_SIDES)) return WAIT;
                int done = j.action.apply(level, cp);
                if (done > 0) LegacyRestore.keep(level, cp, LegacyRestore.ALL_SIDES);
                j.restored += done;
            } else {
                int[] r = LegacyRestore.restoreStoredCounting(level, cp, j.namespace, end);
                j.restored += r[0];
                if (r[2] == 1) return MORE;
                if (r[2] == 2) return WAIT;
            }
        } catch (RuntimeException e) {
            RTMCore.LOGGER.error("[RTM legacy] restoring chunk {} failed", cp, e);
        }
        release(j, level, cp);
        return DONE;
    }


    private static void finish(RestoreJob j) {
        job = null;
        if (j.onDone != null) j.onDone.accept(j);
    }

    private static void release(RestoreJob j, ServerLevel level, ChunkPos cp) {
        it.unimi.dsi.fastutil.longs.LongOpenHashSet set = j.claimed.get(level.dimension());
        if (set != null) set.remove(cp.toLong());
    }

    /**
     * true while the running restore still has to do this chunk: the restore on chunk load waits for it, so the job
     * restores (and counts) what it was started for; the rest of the chunk (other mods) is restored on load after
     */
    static boolean claims(ServerLevel level, ChunkPos cp) {
        RestoreJob j = job;
        if (j == null) return false;
        it.unimi.dsi.fastutil.longs.LongOpenHashSet set = j.claimed.get(level.dimension());
        return set != null && set.contains(cp.toLong());
    }

    static void stop() {
        job = null;
    }
}
