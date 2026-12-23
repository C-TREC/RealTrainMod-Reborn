package tw.com.c_trec.rtmr.serverpack;

import jp.ngt.rtm.RTMCore;
import net.minecraft.network.chat.Component;

import java.io.DataInputStream;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Server packs, client side: the download from the server this client is connected to. Packets arrive on the
 * network thread and are handed to one worker thread in order (manifest, writing chunks, building the packs), so
 * neither the network thread nor the game waits for the disk. The game goes on meanwhile: objects whose
 * model set is still missing draw nothing ({@link ServerPacks#isDownloading}), and once every pack is complete the
 * packs are added with a pack reload.
 */
public final class ClientServerPacks {
    private static final ExecutorService WORKER = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "RTM server pack client");
        t.setDaemon(true);
        return t;
    });

    /**
     * files that arrived whole are made durable (flushed to the disk), checked against their hash and named by it on
     * these threads, not on the worker: one at a time on the worker, a run of small files went at the pace of the disk's
     * flushes (tens of files a second)
     */
    private static final int FINISH_THREADS = 4;
    /** files handed to the finishing threads and not done yet, at most (the worker waits beyond: no unbounded backlog) */
    private static final int FINISH_BACKLOG = 256;
    private static final ExecutorService FINISH = Executors.newFixedThreadPool(FINISH_THREADS, r -> {
        Thread t = new Thread(r, "RTM server pack cache");
        t.setDaemon(true);
        return t;
    });
    private static final java.util.concurrent.Semaphore FINISH_SLOTS = new java.util.concurrent.Semaphore(FINISH_BACKLOG);

    /** the download of the current connection (worker thread only), null when there is none */
    private static Download current;

    /** how the messages reach the server */
    public interface Transport {
        void send(PacketServerPack packet);
    }

    private static final long CHANNEL_WAIT_NANOS = 15_000_000_000L;
    private static Transport transport = p -> {
        // the offer comes at the join, possibly before the server's announcement of the channels it receives; a reply
        // sent before that would be dropped without a word: waits for it (worker thread)
        long until = System.nanoTime() + CHANNEL_WAIT_NANOS;
        while (!RTMCore.NETWORK_WRAPPER.canSendToServer()) {
            if (System.nanoTime() > until) {
                throw new IllegalStateException("the server does not receive the RTM channel");
            }
            try {
                Thread.sleep(20);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new IllegalStateException(e);
            }
        }
        RTMCore.NETWORK_WRAPPER.sendToServer(p);
    };

    /** what the download needs from the game client ({@link ClientServerPacksMc}) */
    public interface Env {
        /** the address of the server, "host:port" in lower case: the key of its cache folder, settings and consent */
        String serverAddress();

        /**
         * the packs and terms of a server the player has not agreed to (or that changed since): ask before anything is
         * downloaded (answer on any thread)
         */
        void askConsent(Consent c, java.util.function.Consumer<Boolean> answer);

        /** a chat line */
        void message(Component c);

        /** load the packs now in {@link ServerPacks#active} (pack reload), then run {@code done} */
        void loadPacks(Runnable done);

        /**
         * the server changed its packs while the player plays and the new ones are downloaded: ask whether to load them
         * now ({@code true}) or at the next join (answer on any thread, possibly never)
         */
        void askApplyUpdate(Update u, java.util.function.Consumer<Boolean> answer);
    }

    /** a new version of the server's packs, downloaded: what differs from the packs loaded now */
    public record Update(List<String> packsAdded, List<String> packsRemoved, int filesChanged, long bytesDownloaded) {
    }

    private static volatile Env env;

    static Env env() {
        Env e = env;
        return e != null ? e : (env = new ClientServerPacksMc());
    }

    private ClientServerPacks() {
    }

    // ---- progress (read by the HUD on the render thread)

    public static volatile Progress progress;

    public record Progress(long doneBytes, long totalBytes, double bytesPerSec, int queuePosition, String error, boolean finished) {
    }

    /** what the player is asked to agree to: the server's terms and its packs */
    public record Consent(String address, String terms, List<ConsentPack> packs, long downloadBytes, boolean docsPerPack) {
        public int scripts() {
            int n = 0;
            for (ConsentPack p : this.packs) {
                n += p.scripts();
            }
            return n;
        }

        /** what was shown, remembered per server: asked again when it changes */
        byte[] hash() {
            java.io.ByteArrayOutputStream o = new java.io.ByteArrayOutputStream();
            o.writeBytes("rtmr-serverpack-consent-3\0".getBytes(java.nio.charset.StandardCharsets.UTF_8));
            o.writeBytes(this.terms.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            for (ConsentPack p : this.packs) {
                o.writeBytes(("\0" + p.name() + "\0" + p.scripts() + "\0" + p.docName() + "\0" + p.doc())
                        .getBytes(java.nio.charset.StandardCharsets.UTF_8));
            }
            return SpHash.sha256(o.toByteArray());
        }
    }

    /**
     * @param scripts the pack's scripts; @param docName the pack's document (readme), "" = none; @param doc its text
     */
    public record ConsentPack(String name, int scripts, String docName, String doc) {
    }

    static Consent consentOf(String address, SpMessage.Manifest m) {
        List<ConsentPack> packs = new ArrayList<>();
        long bytes = 0;
        for (SpMessage.PackInfo p : m.packs()) {
            int scripts = 0;
            for (SpMessage.FileInfo f : p.files()) {
                String n = f.path().toLowerCase(java.util.Locale.ROOT);
                if (n.endsWith(".js") || n.endsWith(".groovy")) {
                    scripts++;
                }
            }
            bytes += p.wireBytes();
            packs.add(new ConsentPack(p.name(), scripts, p.docName(), p.doc()));
        }
        return new Consent(address, m.terms(), packs, bytes, m.docsPerPack());
    }

    // ---- entry points

    /** config ServerPacks/useServerPacks: false = the offers of servers are not taken (no download) */
    public static volatile boolean useServerPacks = true;

    /** the player was told this connection's offer is not taken (worker thread): not again for a reload's offer */
    private static boolean toldNotUsed;

    /** network thread */
    public static void onPacket(PacketServerPack packet) {
        if (!useServerPacks) {
            if (packet.kind == PacketServerPack.OFFER) {
                WORKER.execute(() -> {
                    if (toldNotUsed) {
                        return;
                    }
                    toldNotUsed = true;
                    RTMCore.LOGGER.info("[RTM] Server packs: the server offers packs; not taken (config ServerPacks/useServerPacks=false)");
                    env().message(Component.translatable("rtmr.serverpack.notused"));
                });
            }
            return;
        }
        if (packet.offeredProtocol() == PacketServerPack.PROTOCOL) {
            // at once, before the server's model list that follows is handled on the game thread: its model sets come
            // with the packs, so they are not noticed as "not installed here"
            ServerPacks.setDownloading(true);
        }
        WORKER.execute(() -> {
            try {
                handle(packet);
            } catch (Throwable t) {
                // whatever fails, the download must end, or the client keeps waiting for its packs
                RTMCore.LOGGER.error("[RTM] Server packs: download failed", t);
                fail(t.toString());
            }
        });
    }

    /** the player left the server: the received packs are dropped */
    public static void onDisconnect() {
        WORKER.execute(() -> {
            closeWriters(current);
            current = null;
            progress = null;
            toldNotUsed = false;
            ServerPacks.setDownloading(false);
            List<VirtualServerPack> old = ServerPacks.received();
            if (!old.isEmpty()) {
                ServerPacks.setReceived(null, List.of(), List.of());
                for (VirtualServerPack p : old) {
                    p.close();
                }
                // the local packs alone again (the model sets of the server packs go)
                env().loadPacks(() -> {
                });
            }
        });
    }

    // ---- worker thread

    private static final class Download {
        final String address;
        final Path dir;
        SpMessage.Manifest manifest;
        final List<SpMessage.ManifestPart> manifestParts = new ArrayList<>();
        final Map<Integer, SpMessage.FileInfo> infoById = new LinkedHashMap<>();
        /** files being received (the first file id of each missing content) and their writers */
        final Map<Integer, ServerPackCache.Writer> writers = new LinkedHashMap<>();
        /** files on the finishing threads (worker thread only) */
        int finishing;
        List<SpMessage.Want> wants;
        long total;
        long done;
        long rateStart = System.nanoTime();
        long rateBytes;
        double rate;
        int queue;

        Download(String address) {
            this.address = address;
            this.dir = ServerPackCache.dir(address);
        }
    }

    private static void handle(PacketServerPack packet) throws IOException {
        switch (packet.kind) {
            case PacketServerPack.OFFER -> offer(packet.offeredProtocol());
            case PacketServerPack.MESSAGE -> {
                Download d = current;
                if (d != null) {
                    message(d, packet.data);
                }
            }
            default -> {
            }
        }
    }

    private static void offer(int protocol) {
        if (protocol != PacketServerPack.PROTOCOL) {
            RTMCore.LOGGER.warn("[RTM] Server packs: the server speaks protocol {}, this client {}; no server packs", protocol, PacketServerPack.PROTOCOL);
            showError(Component.translatable("rtmr.serverpack.protocol"));
            return;
        }
        // a new offer (the server reloaded its packs): the download of before ends, what it received stays in the cache
        closeWriters(current);
        Download d = new Download(env().serverAddress());
        current = d;
        ServerPacks.setDownloading(true);
        progress = new Progress(0, 0, 0, 0, null, false);
        send(SpMessage.finished());
    }

    private static void message(Download d, byte[] msg) throws IOException {
        SpMessage.check(msg.length > 0, "empty");
        DataInputStream in = SpMessage.body(msg);
        switch (msg[0]) {
            case SpMessage.MANIFEST -> manifestPart(d, SpMessage.readManifestPart(in));
            case SpMessage.CHUNK -> chunk(d, SpMessage.readChunk(in));
            case SpMessage.QUEUED -> {
                d.queue = in.readInt();
                publish(d, null, false);
            }
            case SpMessage.ERROR -> {
                String m = in.readUTF();
                RTMCore.LOGGER.warn("[RTM] Server packs: the server ended the download: {}", m);
                end(m);
            }
            default -> throw new IOException("message " + msg[0]);
        }
    }

    private static void manifestPart(Download d, SpMessage.ManifestPart part) throws IOException {
        SpMessage.check(d.manifest == null && part.index() == d.manifestParts.size() && (d.manifestParts.isEmpty()
                || d.manifestParts.get(0).count() == part.count()), "manifest part " + part.index());
        d.manifestParts.add(part);
        if (part.index() < part.count() - 1) {
            return;
        }
        // the whole manifest: segments of one pack in a row are one pack
        List<SpMessage.PackInfo> packs = new ArrayList<>();
        for (SpMessage.ManifestPart p : d.manifestParts) {
            for (SpMessage.PackInfo seg : p.segments()) {
                SpMessage.PackInfo last = packs.isEmpty() ? null : packs.get(packs.size() - 1);
                if (last != null && last.name().equals(seg.name())) {
                    List<SpMessage.FileInfo> files = new ArrayList<>(last.files());
                    files.addAll(seg.files());
                    packs.set(packs.size() - 1, last.withFiles(files));
                } else {
                    packs.add(seg);
                }
            }
        }
        String terms = d.manifestParts.get(0).terms(); // the first part carries the terms and the required packs
        List<String> required = d.manifestParts.get(0).required();
        boolean docsPerPack = d.manifestParts.get(0).docsPerPack();
        d.manifestParts.clear();
        manifest(d, new SpMessage.Manifest(packs, terms, required, docsPerPack));
    }

    private static void manifest(Download d, SpMessage.Manifest m) throws IOException {
        d.manifest = m;
        // what the cache has: complete files are used, a broken-off one goes on from its last whole chunk
        Set<String> contents = new HashSet<>();
        List<SpMessage.Want> wants = new ArrayList<>();
        long checkStart = System.nanoTime();
        ServerPackCache.Folder folder = ServerPackCache.Folder.read(d.dir);
        long cached = 0;
        for (SpMessage.PackInfo p : m.packs()) {
            for (SpMessage.FileInfo f : p.files()) {
                SpMessage.check(!d.infoById.containsKey(f.id()), "file id " + f.id());
                d.infoById.put(f.id(), f);
                if (!contents.add(ServerPackCache.name(f))) {
                    continue; // same content as an earlier file
                }
                ServerPackCache.Resume r = ServerPackCache.resumeFrom(d.dir, f, folder);
                if (r.complete()) {
                    cached += f.wireSize();
                    continue;
                }
                long have = Math.min(f.wireSize(), (long) r.from() * SpMessage.CHUNK_BYTES);
                cached += have;
                d.writers.put(f.id(), new ServerPackCache.Writer(d.dir, f, r.from()));
                wants.add(new SpMessage.Want(f.id(), r.from()));
                d.total += f.wireSize() - have;
            }
        }
        // files the server no longer has go; not those of the packs loaded now (a reload's offer while playing): they go
        // once the new packs are loaded instead
        Set<String> keep = new HashSet<>(contents);
        for (VirtualServerPack p : ServerPacks.received()) {
            keep.addAll(p.contentNames());
        }
        ServerPackCache.removeOthers(d.dir, keep);
        RTMCore.LOGGER.info("[RTM] Server packs: {} pack(s), {} KB cached, {} KB to download (cache checked in {} ms)", m.packs().size(),
                cached / 1024, d.total / 1024, (System.nanoTime() - checkStart) / 1_000_000);
        d.wants = wants;
        // the player agrees to the packs and terms first (once per server, again when they change); nothing to agree to
        // when a reload took every pack away
        Consent c = consentOf(d.address, m);
        byte[] shown = c.hash();
        if (m.packs().isEmpty() || Consents.agreed(d.address, shown)) {
            accepted(d, shown);
            return;
        }
        publish(d, null, false);
        env().askConsent(c, ok -> WORKER.execute(() -> {
            if (current != d) {
                return;
            }
            if (ok) {
                Consents.remember(d.address, shown);
                try {
                    accepted(d, shown);
                } catch (IOException | RuntimeException e) {
                    fail(e.toString());
                }
            } else {
                RTMCore.LOGGER.info("[RTM] Server packs: declined by the player, not downloaded");
                send(SpMessage.error("declined"));
                declined();
            }
        }));
    }

    private static void accepted(Download d, byte[] shown) throws IOException {
        send(SpMessage.accept(shown));
        if (d.wants.isEmpty()) {
            complete(d);
            return;
        }
        for (byte[] req : SpMessage.requestParts(d.wants)) {
            send(req);
        }
        publish(d, null, false);
    }

    /** the player said no: nothing is downloaded, the models of the packs are simply missing */
    private static void declined() {
        end(null);
        progress = null;
    }

    private static void chunk(Download d, SpMessage.Chunk c) throws IOException {
        ServerPackCache.Writer w = d.writers.get(c.fileId());
        send(SpMessage.ack(c.seq()));
        if (w == null || c.index() < w.next) {
            return; // not asked for, or already here
        }
        SpMessage.check(c.index() == w.next, "chunk " + c.index() + " of file " + c.fileId() + ", expected " + w.next);
        boolean last = w.append(c.data());
        d.done += c.data().length;
        d.rateBytes += c.data().length;
        d.queue = 0;
        if (last) {
            d.writers.remove(c.fileId());
            finishLater(d, w);
        }
        long now = System.nanoTime();
        double dt = (now - d.rateStart) / 1e9;
        if (dt >= 0.5) {
            double r = d.rateBytes / dt;
            d.rate = d.rate == 0 ? r : d.rate * 0.6 + r * 0.4;
            d.rateStart = now;
            d.rateBytes = 0;
        }
        if (!completeIfDone(d)) {
            publish(d, null, false);
        }
    }

    /** every file is received and finished: the packs are made (worker thread) */
    private static boolean completeIfDone(Download d) throws IOException {
        if (!d.writers.isEmpty() || d.finishing > 0) {
            return false;
        }
        complete(d);
        return true;
    }

    /**
     * a file that arrived whole: made durable and checked on a finishing thread, then counted on the worker (an error
     * ends the download like one on the worker; the files of a download that ended meanwhile are kept, they are whole)
     */
    private static void finishLater(Download d, ServerPackCache.Writer w) {
        FINISH_SLOTS.acquireUninterruptibly();
        d.finishing++;
        FINISH.execute(() -> {
            Throwable error = null;
            try {
                w.finish();
            } catch (Throwable t) {
                // handed to the worker below, which ends the download with it
                error = t;
            } finally {
                FINISH_SLOTS.release();
            }
            Throwable e = error;
            WORKER.execute(() -> {
                d.finishing--;
                if (current != d) {
                    return; // ended meanwhile
                }
                try {
                    if (e != null) {
                        throw e;
                    }
                    completeIfDone(d);
                } catch (Throwable t) {
                    // whatever fails, the download must end, or the client keeps waiting for its packs
                    RTMCore.LOGGER.error("[RTM] Server packs: download failed", t);
                    fail(t.toString());
                }
            });
        });
    }

    /** every file is here: check them, make the packs and load them */
    private static void complete(Download d) throws IOException {
        List<VirtualServerPack> packs = new ArrayList<>();
        for (SpMessage.PackInfo p : d.manifest.packs()) {
            Map<String, VirtualServerPack.Stored> files = new LinkedHashMap<>();
            for (SpMessage.FileInfo f : p.files()) {
                files.put(f.path(), new VirtualServerPack.Stored(f, d.dir.resolve(ServerPackCache.name(f))));
            }
            packs.add(new VirtualServerPack(p.name(), files));
        }
        List<VirtualServerPack> loaded = ServerPacks.received();
        if (!loaded.isEmpty() && d.address.equals(ServerPacks.server())) {
            update(d, loaded, packs);
            return;
        }
        load(d, packs);
    }

    /** the packs are loaded (the first ones of this connection, or a new version the player wants now) */
    private static void load(Download d, List<VirtualServerPack> packs) {
        List<VirtualServerPack> before = ServerPacks.received();
        ServerPacks.setReceived(d.address, packs, d.manifest.required());
        publish(d, null, true);
        RTMCore.LOGGER.info("[RTM] Server packs: received {}, loading", ServerPacks.names(packs));
        // "downloading" until the packs are loaded: a model list of the server that comes before (a rejoin loads from the
        // cache in seconds, the list may come first) names model sets that are on their way, not missing
        env().loadPacks(() -> {
            if (!before.isEmpty()) {
                // the packs of before are out of the loaders now: closed, and their files no longer needed deleted
                Set<String> keep = new HashSet<>();
                for (VirtualServerPack p : packs) {
                    keep.addAll(p.contentNames());
                }
                for (VirtualServerPack p : before) {
                    if (!packs.contains(p)) p.close();
                }
                WORKER.execute(() -> {
                    if (ServerPacks.received().equals(packs)) {
                        ServerPackCache.removeOthers(d.dir, keep);
                    }
                });
            }
            if (current == d) {
                ServerPacks.setDownloading(false);
                env().message(Component.translatable("rtmr.serverpack.loaded", packs.size()));
            }
        });
    }

    /**
     * a new version of the packs of the server this client plays on is here: nothing to do when it holds the same files,
     * else the player chooses to load it now or at the next join (the cache has it then). Until the answer, model sets
     * of the server that are not loaded here are not reported missing (they are on their way).
     */
    private static void update(Download d, List<VirtualServerPack> loaded, List<VirtualServerPack> packs) {
        Map<String, VirtualServerPack> was = new LinkedHashMap<>();
        for (VirtualServerPack p : loaded) {
            was.put(p.name(), p);
        }
        List<String> added = new ArrayList<>();
        int changed = 0;
        for (VirtualServerPack p : packs) {
            VirtualServerPack o = was.remove(p.name());
            if (o == null) {
                added.add(p.name());
            } else {
                changed += p.filesDifferentFrom(o);
            }
        }
        List<String> removed = new ArrayList<>(was.keySet());
        if (added.isEmpty() && removed.isEmpty() && changed == 0) {
            RTMCore.LOGGER.info("[RTM] Server packs: the server's new packs hold the same files as the loaded ones");
            ServerPacks.setDownloading(false);
            progress = null;
            return;
        }
        publish(d, null, true);
        Update u = new Update(added, removed, changed, d.total);
        RTMCore.LOGGER.info("[RTM] Server packs: new version received ({} pack(s) added {}, removed {}, {} file(s) changed); asking the player",
                added.size(), added, removed, changed);
        env().askApplyUpdate(u, now -> WORKER.execute(() -> {
            if (current != d) {
                return; // left, or a newer version came
            }
            if (now) {
                RTMCore.LOGGER.info("[RTM] Server packs: loading the new version now");
                load(d, packs);
            } else {
                RTMCore.LOGGER.info("[RTM] Server packs: the new version is loaded at the next join");
                ServerPacks.setDownloading(false);
                jp.ngt.rtm.modelpack.ModelPackManager.INSTANCE.resolveEpoch++;
            }
        }));
    }

    // ----

    private static void send(byte[] message) {
        transport.send(PacketServerPack.message(message));
    }

    private static void fail(String reason) {
        if (current != null) {
            try {
                send(SpMessage.error(reason));
            } catch (RuntimeException e) {
                RTMCore.LOGGER.warn("[RTM] Server packs: cannot tell the server the download failed", e);
            }
        }
        end(reason);
    }

    private static void end(String error) {
        Download d = current;
        current = null;
        closeWriters(d);
        ServerPacks.setDownloading(false);
        progress = error == null ? null : new Progress(d != null ? d.done : 0, d != null ? d.total : 0, 0, 0, error, true);
        if (error != null) {
            showError(Component.translatable("rtmr.serverpack.failed", error));
        }
        // model sets that never come: the usual "not installed" boxes / notice again
        jp.ngt.rtm.modelpack.ModelPackManager.INSTANCE.resolveEpoch++;
    }

    /** a broken-off download: the parts written so far stay for the next time (resume) */
    private static void closeWriters(Download d) {
        if (d != null) {
            d.writers.values().forEach(ServerPackCache.Writer::close);
            d.writers.clear();
        }
    }

    private static void publish(Download d, String error, boolean finished) {
        progress = new Progress(d.done, d.total, d.rate, d.queue, error, finished);
    }

    private static void showError(Component c) {
        env().message(c.copy().withStyle(net.minecraft.ChatFormatting.RED));
    }
}
