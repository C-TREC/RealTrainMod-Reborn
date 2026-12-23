package tw.com.c_trec.rtmr.serverpack;

import jp.ngt.rtm.RTMCore;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import tw.com.c_trec.rtmr.compat.pack.PackFileNames;

import java.io.DataInputStream;
import java.io.IOException;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;

/**
 * Server packs, server side: one {@link Session} per player that is offered the packs, and one sender thread that
 * does all the work after the client took the offer (reading files, sending messages), so the server thread never
 * waits for it and the messages of a player leave in order.
 * <p>
 * Flow control: a player has at most {@code window} bytes sent and not yet acknowledged; the window follows the
 * measured round trip and throughput (twice the bytes acknowledged per round trip, 1 to 8 MiB), so a fast player is
 * kept busy and a slow one never piles data up in the server's memory. On top of that the per-player and total rate
 * limits of the config and a maximum number of players downloading at the same time (the others wait in a queue).
 */
public final class ServerPackService {
    static final long MIN_WINDOW = 1L << 20;
    static final long MAX_WINDOW = 8L << 20;
    /** no acknowledgement for this long while data is outstanding: the download is ended */
    static final long ACK_TIMEOUT_NANOS = 60_000_000_000L;

    /** config (RTMConfig, category Model): 0 = no limit */
    public static volatile int maxKBpsPerPlayer = 0;
    public static volatile int maxKBpsTotal = 0;
    public static volatile int maxDownloads = 3;
    /** packs players cannot turn off (config requiredPacks: names in rtm_server_packs/, with or without .zip) */
    public static volatile List<String> requiredPacks = List.of();
    /** the packs' documents are shown one screen per pack (config consentDocs perPack), else listed on one screen (list) */
    public static volatile boolean docsPerPack = true;

    /**
     * packs of rtm_server_packs/ the server neither loads nor hands out (config disabledPacks, set by
     * {@code /rtm serverpack disable|enable}): their files are closed, so they can be replaced while the server runs
     */
    public static volatile List<String> disabledPacks = List.of();

    /** the names of the served packs that requiredPacks lists (case ignored, ".zip" / ".jar" optional) */
    static List<String> required(List<SpMessage.PackInfo> packs) {
        List<String> out = new java.util.ArrayList<>();
        for (SpMessage.PackInfo p : packs) {
            if (listed(requiredPacks, p.name())) out.add(p.name());
        }
        return out;
    }

    /** the pack (file or folder name in rtm_server_packs/) is turned off by config disabledPacks */
    public static boolean isDisabled(String packName) {
        return listed(disabledPacks, packName);
    }

    /** {@code packName} is in a config list of pack names (case ignored, ".zip" / ".jar" optional in the list) */
    static boolean listed(List<String> names, String packName) {
        String n = packName.toLowerCase(java.util.Locale.ROOT);
        String bare = PackFileNames.stripArchiveExtension(n);
        for (String r : names) {
            String l = r.trim().toLowerCase(java.util.Locale.ROOT);
            if (!l.isEmpty() && (l.equals(n) || l.equals(bare))) return true;
        }
        return false;
    }

    /** how the messages reach a player */
    public interface Transport {
        void send(ServerPlayer player, PacketServerPack packet);
    }

    private static Transport transport = (player, packet) -> RTMCore.NETWORK_WRAPPER.sendTo(packet, player);

    /** the server's terms shown to players before the download, {@code config/rtmr_server_pack_terms.txt} ("" = none) */
    static volatile String terms = "";

    static String readTerms() {
        java.nio.file.Path f = dev.architectury.platform.Platform.getConfigFolder().resolve("rtmr_server_pack_terms.txt");
        try {
            if (java.nio.file.Files.isRegularFile(f)) {
                String t = java.nio.file.Files.readString(f, java.nio.charset.StandardCharsets.UTF_8).strip();
                return t.length() > 16_000 ? t.substring(0, 16_000) : t;
            }
        } catch (IOException | RuntimeException e) {
            RTMCore.LOGGER.warn("[RTM] Server packs: cannot read {}", f, e);
        }
        return "";
    }

    private static volatile CompletableFuture<ServerPackRepository> repository;
    private static final Map<UUID, Session> SESSIONS = new ConcurrentHashMap<>();
    /** sessions a new offer replaced: the sender drops their work */
    private static final ConcurrentLinkedQueue<Session> RETIRED = new ConcurrentLinkedQueue<>();
    private static Sender sender;

    private ServerPackService() {
    }

    // ---- lifecycle (RTMCore)

    public static void register() {
        dev.architectury.event.events.common.LifecycleEvent.SERVER_STARTED.register(server -> {
            if (server.isDedicatedServer()) {
                serverStarting(server);
            }
        });
        dev.architectury.event.events.common.LifecycleEvent.SERVER_STOPPED.register(server -> serverStopped());
        tw.com.c_trec.rtmr.platform.event.ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> offer(server, handler.player));
        dev.architectury.event.events.common.PlayerEvent.PLAYER_QUIT.register(ServerPackService::playerLeft);
    }

    public static synchronized void serverStarting(MinecraftServer server) {
        repository = CompletableFuture.supplyAsync(() -> {
            terms = readTerms();
            ServerPackRepository repo = ServerPackRepository.scan(ServerPackRepository.folder());
            if (!ServerPackRepository.isEmpty(repo)) {
                RTMCore.LOGGER.info("[RTM] Server packs: {} pack(s), {} KB to send", repo.packs().size(), repo.wireBytes() / 1024);
            }
            return repo;
        });
        repository.whenComplete((repo, t) -> {
            if (t != null) {
                Throwable cause = cause(t);
                RTMCore.LOGGER.error("[RTM] Server packs are off: {} (/rtm serverpack reload tries again)", cause.getMessage(), cause);
            }
        });
        repository.thenAccept(repo -> {
            if (!ServerPackRepository.isEmpty(repo)) {
                server.execute(() -> {
                    for (ServerPlayer p : server.getPlayerList().getPlayers()) {
                        offer(server, p);
                    }
                });
            }
        });
        if (sender == null) {
            sender = new Sender();
            sender.start();
        }
    }

    public static synchronized void serverStopped() {
        SESSIONS.clear();
        if (sender != null) {
            sender.running = false;
            sender.interrupt();
            sender = null;
        }
        CompletableFuture<ServerPackRepository> r = repository;
        repository = null;
        if (r != null) {
            r.thenAccept(ServerPackRepository::close);
        }
    }

    static ServerPackRepository repositoryNow() {
        CompletableFuture<ServerPackRepository> r = repository;
        return r != null && r.isDone() && !r.isCompletedExceptionally() ? r.join() : null;
    }

    /** a player's play connection is ready: offer the packs (not to the owner of a single player world) */
    public static void offer(MinecraftServer server, ServerPlayer player) {
        ServerPackRepository repo = repositoryNow();
        if (ServerPackRepository.isEmpty(repo) || server.isSingleplayerOwner(player.getGameProfile())) {
            return;
        }
        offer(player, repo);
    }

    /** offers {@code repo} (also an empty one, after a reload took every pack away); a download of before ends */
    private static void offer(ServerPlayer player, ServerPackRepository repo) {
        Session s = new Session(player, repo);
        Session old = SESSIONS.put(player.getUUID(), s);
        if (old != null) {
            old.state = Phase.CLOSED;
            RETIRED.add(old);
            wake();
        }
        transport.send(player, PacketServerPack.offer());
    }

    // ---- /rtm serverpack reload

    /**
     * @param diff what changed (null when nothing was scanned: {@code error}); @param termsChanged the terms file
     * changed; @param offered players offered the new packs
     */
    public record ReloadResult(ServerPackRepository.Diff diff, boolean termsChanged, int packs, int offered, String error) {
        public boolean changed() {
            return this.diff != null && (!this.diff.none() || this.termsChanged);
        }
    }

    private static final java.util.concurrent.atomic.AtomicBoolean RELOADING = new java.util.concurrent.atomic.AtomicBoolean();

    /**
     * The packs of {@code folder} scanned again while the server runs: when something changed, {@code reloadOwn} loads
     * the server's own packs again, then every player online is offered the new packs (players download only what
     * changed and choose when to load them). Downloads under way end and start over from the new packs (what they
     * received stays in their cache). Unchanged: nothing else happens.
     */
    public static CompletableFuture<ReloadResult> reload(MinecraftServer server, java.nio.file.Path folder,
                                                         java.util.function.Supplier<CompletableFuture<?>> reloadOwn) {
        CompletableFuture<ServerPackRepository> current = repository;
        if (current == null || !current.isDone()) {
            return CompletableFuture.completedFuture(new ReloadResult(null, false, 0, 0, "the server packs are still being scanned"));
        }
        if (!RELOADING.compareAndSet(false, true)) {
            return CompletableFuture.completedFuture(new ReloadResult(null, false, 0, 0, "a reload is already running"));
        }
        ServerPackRepository old = repositoryNow();
        record Scanned(ServerPackRepository repo, ServerPackRepository.Diff diff, String terms) {
        }
        CompletableFuture<ReloadResult> out = new CompletableFuture<>();
        CompletableFuture.supplyAsync(() -> {
            String t = readTerms();
            ServerPackRepository repo = ServerPackRepository.scan(folder, old);
            return new Scanned(repo, ServerPackRepository.diff(old, repo), t);
        }).thenCompose(sc -> {
            boolean termsChanged = !sc.terms.equals(terms);
            if (sc.diff.none() && !termsChanged) {
                sc.repo.close();
                return CompletableFuture.completedFuture(new ReloadResult(sc.diff, false, sc.repo.packs().size(), 0, null));
            }
            RTMCore.LOGGER.info("[RTM] Server packs: reload: {} pack(s) added {}, removed {}, {} file(s) new or changed, {} removed, {} KB to send{}",
                    sc.diff.packsAdded().size(), sc.diff.packsAdded(), sc.diff.packsRemoved(), sc.diff.filesChanged(), sc.diff.filesRemoved(),
                    sc.diff.bytesToSend() / 1024, termsChanged ? ", new terms" : "");
            CompletableFuture<?> own = reloadOwn != null ? reloadOwn.get() : CompletableFuture.completedFuture(null);
            return own.handle((x, t) -> {
                if (t != null) RTMCore.LOGGER.error("[RTM] Server packs: reload: the server's own packs did not reload", t);
                return null;
            }).thenCompose(x -> {
                CompletableFuture<ReloadResult> swapped = new CompletableFuture<>();
                server.execute(() -> {
                    try {
                        swapped.complete(new ReloadResult(sc.diff, termsChanged, sc.repo.packs().size(), swap(server, sc.repo, sc.terms), null));
                    } catch (Throwable e) {
                        // handed to the reload's future, whose completion reports it
                        swapped.completeExceptionally(e);
                    }
                });
                return swapped;
            });
        }).whenComplete((r, t) -> {
            RELOADING.set(false);
            if (t != null) {
                Throwable cause = cause(t);
                RTMCore.LOGGER.error("[RTM] Server packs: reload failed", cause);
                out.complete(new ReloadResult(null, false, 0, 0, cause.getMessage() != null ? cause.getMessage() : cause.toString()));
            } else {
                out.complete(r);
            }
        });
        return out;
    }

    /**
     * a request part from a client: only files of {@code repo}, each one once in the whole request (a client asks for
     * every file it lacks once, so anything else is not a real client)
     * @param seen the files of the earlier parts; the part's files are added
     */
    static void checkWants(ServerPackRepository repo, Set<Integer> seen, List<SpMessage.Want> wants) throws IOException {
        SpMessage.check(seen.size() + wants.size() <= repo.fileCount(), "request size");
        for (SpMessage.Want w : wants) {
            SpMessage.check(repo.entry(w.fileId()) != null, "no file " + w.fileId());
            SpMessage.check(seen.add(w.fileId()), "file " + w.fileId() + " requested twice");
        }
    }

    /** the exception a future failed with, without the wrapper of a stage that ran it */
    private static Throwable cause(Throwable t) {
        return t instanceof CompletionException && t.getCause() != null ? t.getCause() : t;
    }

    /** server thread: {@code repo} is served from now on, every player online (with packs of before or not) offered it */
    private static int swap(MinecraftServer server, ServerPackRepository repo, String newTerms) {
        ServerPackRepository old = repositoryNow();
        terms = newTerms;
        repository = CompletableFuture.completedFuture(repo);
        int offered = 0;
        // the players online, and any other the packs went to
        Map<UUID, ServerPlayer> players = new java.util.LinkedHashMap<>();
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            players.put(p.getUUID(), p);
        }
        for (Session s : SESSIONS.values()) {
            if (s.state != Phase.CLOSED) {
                players.putIfAbsent(s.player.getUUID(), s.player);
            }
        }
        for (ServerPlayer p : players.values()) {
            Session s = SESSIONS.get(p.getUUID());
            if (s != null && s.repo == repo) {
                continue; // joined meanwhile, offered these already
            }
            if (server.isSingleplayerOwner(p.getGameProfile())) {
                continue;
            }
            if (s == null && ServerPackRepository.isEmpty(repo)) {
                continue; // had nothing, gets nothing
            }
            offer(p, repo);
            offered++;
        }
        if (old != null && old != repo) {
            old.close(); // the sessions of it are closed: their sender work ends
        }
        return offered;
    }

    public static void playerLeft(ServerPlayer player) {
        Session s = SESSIONS.remove(player.getUUID());
        if (s != null) {
            s.state = Phase.CLOSED;
            wake();
        }
    }

    // ---- packets (network thread)

    public static void onPacket(ServerPlayer player, PacketServerPack packet) {
        Session s = SESSIONS.get(player.getUUID());
        if (s == null || s.player != player) {
            return;
        }
        try {
            if (packet.kind == PacketServerPack.MESSAGE) {
                s.message(packet.data);
            }
        } catch (IOException | RuntimeException e) {
            RTMCore.LOGGER.warn("[RTM] Server packs: dropped the download of {}: {}", player.getGameProfile().getName(), e.toString());
            s.fail("protocol error");
        }
    }

    static void wake() {
        Sender t = sender;
        if (t != null) {
            synchronized (t.lock) {
                t.signalled = true;
                t.lock.notifyAll();
            }
        }
    }

    // ---- per player

    enum Phase {OFFERED, READY, QUEUED, SENDING, DONE, CLOSED}

    record InFlight(long sentNanos, int bytes) {
    }

    static final class Session {
        final ServerPlayer player;
        /** the packs offered to this player (a reload offers new ones in a new session) */
        final ServerPackRepository repo;
        volatile Phase state = Phase.OFFERED;
        /** messages for the sender thread to send, in order */
        final ConcurrentLinkedQueue<byte[]> outbox = new ConcurrentLinkedQueue<>();
        /** acknowledgements from the network thread (chunk sequence numbers) */
        final ConcurrentLinkedQueue<Integer> acks = new ConcurrentLinkedQueue<>();
        volatile List<SpMessage.Want> wants;
        /** request parts so far (network thread) */
        final List<SpMessage.Want> requested = new ArrayList<>();
        /** the files of {@link #requested}: each one at most once */
        final Set<Integer> requestedIds = new HashSet<>();

        // sender thread only
        final ArrayDeque<SpMessage.Want> todo = new ArrayDeque<>();
        final Map<Integer, InFlight> inFlight = new HashMap<>();
        long inFlightBytes;
        int nextSeq;
        /** the bytes of the file being sent (as sent) */
        byte[] current;
        SpMessage.FileInfo currentInfo;
        boolean accepted;
        long sentBytes;
        int sentFiles;
        int currentIndex;
        int currentCount;
        long srttNanos = 100_000_000L;
        double ackBytesPerSec = 0;
        long lastAckNanos;
        long rateWindowStart;
        long rateWindowBytes;
        long rateWindowStartSend;
        long sentInWindow;
        int lastQueuePos = -1;

        Session(ServerPlayer player, ServerPackRepository repo) {
            this.player = player;
            this.repo = repo;
        }

        void message(byte[] msg) throws IOException {
            SpMessage.check(msg.length > 0, "empty");
            DataInputStream in = SpMessage.body(msg);
            switch (msg[0]) {
                case SpMessage.FINISHED -> {
                    SpMessage.check(this.state == Phase.OFFERED, "finished twice");
                    this.state = Phase.READY;
                    ServerPackRepository repo = this.repo;
                    this.outbox.addAll(SpMessage.manifestParts(new SpMessage.Manifest(repo.packs(), terms, required(repo.packs()), docsPerPack)));
                    wake();
                }
                case SpMessage.ACCEPT -> {
                    SpMessage.check(this.state == Phase.READY, "accept in " + this.state);
                    byte[] shown = new byte[32];
                    in.readFully(shown);
                    this.accepted = true;
                    DownloadLog.accepted(this, SpHash.hex(shown).substring(0, 16));
                }
                case SpMessage.REQUEST -> {
                    SpMessage.check(this.state == Phase.READY && this.accepted, "request in " + this.state);
                    SpMessage.Request req = SpMessage.readRequest(in);
                    checkWants(this.repo, this.requestedIds, req.wants());
                    this.requested.addAll(req.wants());
                    if (req.last()) {
                        this.wants = List.copyOf(this.requested);
                        this.requested.clear();
                        this.requestedIds.clear();
                        this.state = Phase.QUEUED;
                        wake();
                    }
                }
                case SpMessage.ACK -> {
                    this.acks.add(in.readInt());
                    wake();
                }
                case SpMessage.CANCEL -> {
                    this.state = Phase.DONE;
                    wake();
                }
                case SpMessage.ERROR -> {
                    RTMCore.LOGGER.info("[RTM] Server packs: {} stopped the download: {}", this.player.getGameProfile().getName(), in.readUTF());
                    this.state = Phase.DONE;
                    wake();
                }
                default -> throw new IOException("message " + msg[0]);
            }
        }

        void fail(String reason) {
            if (this.state != Phase.OFFERED && this.state != Phase.CLOSED) {
                this.outbox.add(SpMessage.error(reason));
            }
            this.state = Phase.DONE;
            wake();
        }

        boolean finished() {
            return this.current == null && this.todo.isEmpty() && this.inFlight.isEmpty();
        }
    }

    // ---- the sender thread

    static final class Sender extends Thread {
        final Object lock = new Object();
        /** something happened since the last pass (an acknowledgement, a request): no waiting before the next */
        boolean signalled;
        volatile boolean running = true;
        long totalWindowStart;
        long totalWindowBytes;

        Sender() {
            super("RTM server pack sender");
            this.setDaemon(true);
            this.setPriority(Thread.NORM_PRIORITY - 1);
        }

        @Override
        public void run() {
            while (this.running) {
                boolean busy = false;
                try {
                    busy = this.pass(System.nanoTime());
                } catch (Throwable t) {
                    // this one thread sends to every player: a failed pass must not stop it
                    RTMCore.LOGGER.error("[RTM] Server packs: sender error", t);
                }
                synchronized (this.lock) {
                    try {
                        if (!this.signalled) {
                            this.lock.wait(busy ? 1L : 50L);
                        }
                        this.signalled = false;
                    } catch (InterruptedException e) {
                        if (!this.running) {
                            return;
                        }
                    }
                }
            }
        }

        /** @return true when some player still waits for data the limits held back */
        boolean pass(long now) throws IOException {
            boolean busy = false;
            for (Session r; (r = RETIRED.poll()) != null; ) {
                r.current = null;
                r.todo.clear();
            }
            ServerPackRepository served = repositoryNow();
            if (served != null) {
                served.closeIdleZips(now);
            }
            int sending = 0;
            List<Session> queued = new ArrayList<>();
            for (Iterator<Session> it = SESSIONS.values().iterator(); it.hasNext(); ) {
                Session s = it.next();
                this.flushOutbox(s);
                if (s.state == Phase.CLOSED) {
                    it.remove();
                    continue;
                }
                this.drainAcks(s, now);
                if (s.state == Phase.SENDING) {
                    sending++;
                } else if (s.state == Phase.QUEUED) {
                    queued.add(s);
                }
            }
            int slots = maxDownloads <= 0 ? Integer.MAX_VALUE : maxDownloads;
            int pos = 0;
            for (Session s : queued) {
                if (sending < slots) {
                    sending++;
                    s.todo.addAll(s.wants);
                    s.state = Phase.SENDING;
                    s.lastAckNanos = now;
                } else if (s.lastQueuePos != ++pos) {
                    s.lastQueuePos = pos;
                    this.send(s, SpMessage.queued(pos));
                }
            }
            for (Session s : SESSIONS.values()) {
                if (s.state == Phase.SENDING) {
                    try {
                        busy |= this.pump(s, now);
                    } catch (IOException | RuntimeException e) {
                        RTMCore.LOGGER.error("[RTM] Server packs: cannot send to {}", s.player.getGameProfile().getName(), e);
                        s.current = null;
                        s.todo.clear();
                        s.fail("server error");
                    }
                }
            }
            return busy;
        }

        void flushOutbox(Session s) {
            for (byte[] m; (m = s.outbox.poll()) != null; ) {
                this.send(s, m);
            }
        }

        void send(Session s, byte[] message) {
            if (s.state != Phase.CLOSED) {
                transport.send(s.player, PacketServerPack.message(message));
            }
        }

        void drainAcks(Session s, long now) {
            for (Integer seq; (seq = s.acks.poll()) != null; ) {
                InFlight f = s.inFlight.remove(seq);
                if (f != null) {
                    s.inFlightBytes -= f.bytes;
                    long rtt = Math.max(1L, now - f.sentNanos);
                    s.srttNanos = (s.srttNanos * 7 + rtt) / 8;
                    s.lastAckNanos = now;
                    double dt = Math.max(1e-3, (now - s.rateWindowStart) / 1e9);
                    s.rateWindowBytes += f.bytes;
                    if (dt >= 0.25) {
                        double rate = s.rateWindowBytes / dt;
                        s.ackBytesPerSec = s.ackBytesPerSec == 0 ? rate : s.ackBytesPerSec * 0.7 + rate * 0.3;
                        s.rateWindowStart = now;
                        s.rateWindowBytes = 0;
                    }
                }
            }
            if (s.state == Phase.SENDING && !s.inFlight.isEmpty() && now - s.lastAckNanos > ACK_TIMEOUT_NANOS) {
                RTMCore.LOGGER.warn("[RTM] Server packs: {} stopped acknowledging, download ended", s.player.getGameProfile().getName());
                s.fail("timeout");
            }
        }

        long window(Session s) {
            double bdp = s.ackBytesPerSec * (s.srttNanos / 1e9) * 2;
            return Math.max(MIN_WINDOW, Math.min(MAX_WINDOW, (long) bdp));
        }

        /** @return true when the rate limits (not the window) held this player back */
        boolean pump(Session s, long now) throws IOException {
            ServerPackRepository repo = s.repo;
            while (s.inFlightBytes < this.window(s)) {
                if (s.current == null) {
                    SpMessage.Want w = s.todo.poll();
                    if (w == null) {
                        if (s.finished()) {
                            s.state = Phase.DONE;
                            DownloadLog.finished(s, repo);
                        }
                        return false;
                    }
                    ServerPackRepository.Entry e = repo.entry(w.fileId());
                    int count = SpMessage.chunkCount(e.info.wireSize());
                    if (w.fromChunk() >= count) {
                        continue;
                    }
                    s.current = repo.wireBytes(e);
                    s.currentInfo = e.info;
                    s.currentIndex = w.fromChunk();
                    s.currentCount = count;
                    s.sentFiles++;
                }
                int len = (int) Math.max(0, Math.min(SpMessage.CHUNK_BYTES, s.current.length - (long) s.currentIndex * SpMessage.CHUNK_BYTES));
                if (!this.allow(s, now, len)) {
                    return true;
                }
                int seq = s.nextSeq++;
                this.send(s, SpMessage.chunk(seq, s.currentInfo.id(), s.currentIndex, s.current));
                s.sentBytes += len;
                s.inFlight.put(seq, new InFlight(System.nanoTime(), len));
                s.inFlightBytes += len;
                if (++s.currentIndex >= s.currentCount) {
                    s.current = null;
                    s.currentInfo = null;
                }
            }
            return false;
        }

        /** token buckets over one-second windows: per player and in total */
        boolean allow(Session s, long now, int len) {
            int per = maxKBpsPerPlayer;
            int total = maxKBpsTotal;
            if (now - this.totalWindowStart >= 1_000_000_000L) {
                this.totalWindowStart = now;
                this.totalWindowBytes = 0;
            }
            if (per > 0 && now - s.rateWindowStartSend >= 1_000_000_000L) {
                s.rateWindowStartSend = now;
                s.sentInWindow = 0;
            }
            if (per > 0 && s.sentInWindow + len > per * 1024L && s.sentInWindow > 0) {
                return false;
            }
            if (total > 0 && this.totalWindowBytes + len > total * 1024L && this.totalWindowBytes > 0) {
                return false;
            }
            s.sentInWindow += len;
            this.totalWindowBytes += len;
            return true;
        }
    }
}
