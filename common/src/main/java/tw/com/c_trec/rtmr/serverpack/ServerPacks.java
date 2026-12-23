package tw.com.c_trec.rtmr.serverpack;

import com.anatawa12.fixRtm.io.FIXModelPack;
import jp.ngt.ngtlib.io.FileMatcher;
import jp.ngt.ngtlib.io.ScanResult;
import tw.com.c_trec.rtmr.compat.pack.PackFileNames;

import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Set;

/**
 * Server packs: what RTM's pack loading takes from them (both sides, no client classes here).
 * <ul>
 * <li>dedicated server: the zip files and folders of {@code rtm_server_packs/} are loaded like the other packs, on top
 * ({@link #serverFolderPacks})</li>
 * <li>client: the packs received from the server it is connected to ({@link #received}); the ones the player has not
 * turned off ({@link #active}) load while connected, on top of the local packs or where the player put them among them
 * in the pack manager ({@link ServerPackSettings}, per server)</li>
 * </ul>
 */
public final class ServerPacks {
    private static volatile List<VirtualServerPack> received = Collections.emptyList();
    private static volatile List<VirtualServerPack> active = Collections.emptyList();
    /** the server the packs came from (its address, "host:port" in lower case), null = none */
    private static volatile String server;
    /** packs the server requires (the player cannot turn them off) */
    private static volatile Set<String> required = Set.of();
    /** the player's settings for this server's packs */
    private static volatile ServerPackSettings.Server settings = new ServerPackSettings.Server();
    /** the client waits for server packs: missing model sets draw nothing meanwhile, and are not reported */
    private static volatile boolean downloading;

    private ServerPacks() {
    }

    /** the packs that load: the received ones the player has not turned off, in the server's order */
    public static List<VirtualServerPack> active() {
        return active;
    }

    /** every pack received from the server, in the server's order (turned off or not) */
    public static List<VirtualServerPack> received() {
        return received;
    }

    /** the server the packs came from (its address), null when none */
    public static String server() {
        return server;
    }

    public static boolean isRequired(String name) {
        return required.contains(name);
    }

    /** a copy of the player's settings for the packs of this server */
    public static ServerPackSettings.Server settings() {
        return settings.copy();
    }

    /** the pack manager saved new settings for this server: kept and applied at the next pack load */
    public static synchronized void saveSettings(ServerPackSettings.Server s) {
        String srv = server;
        if (srv == null) return;
        ServerPackSettings.put(srv, s);
        settings = s.copy();
        updateActive();
    }

    /** the player's persona for a server pack (its name), null = as the server's list says */
    public static Boolean personaOverride(String packName) {
        if (packName == null || received.isEmpty()) return null;
        return settings.persona.get(packName);
    }

    /** the received packs as FIXModelPacks, top first (FIXFileLoader#rescan, pack load mode "mods") */
    public static List<FIXModelPack> activeModelPacks() {
        return new ArrayList<>(active);
    }

    /** the packs of a server and what it requires; {@code packs} empty = left the server */
    static synchronized void setReceived(String fromServer, List<VirtualServerPack> packs, List<String> requiredNames) {
        received = Collections.unmodifiableList(new ArrayList<>(packs));
        server = packs.isEmpty() ? null : fromServer;
        required = packs.isEmpty() ? Set.of() : Set.copyOf(requiredNames);
        settings = server == null ? new ServerPackSettings.Server() : ServerPackSettings.get(server);
        updateActive();
    }

    private static void updateActive() {
        List<VirtualServerPack> on = new ArrayList<>();
        for (VirtualServerPack p : received) {
            if (required.contains(p.name()) || !settings.disabled.contains(p.name())) on.add(p);
        }
        active = Collections.unmodifiableList(on);
    }

    /**
     * pack load mode "resourcepacks": the local packs to load ({@code localTopFirst}) with the active server packs put
     * in where the player placed them; top first, each a File (local) or a VirtualServerPack
     */
    public static List<Object> loadOrder(List<File> localTopFirst) {
        List<VirtualServerPack> packs = active;
        if (packs.isEmpty()) return new ArrayList<>(localTopFirst);
        java.util.Map<String, Object> byToken = new java.util.HashMap<>();
        List<String> local = new ArrayList<>();
        for (File f : localTopFirst) {
            local.add(f.getName());
            byToken.put(f.getName(), f);
        }
        List<String> names = new ArrayList<>();
        for (VirtualServerPack p : packs) {
            names.add(p.name());
            byToken.put(ServerPackSettings.SERVER + p.name(), p);
        }
        List<Object> out = new ArrayList<>();
        for (String t : ServerPackSettings.mix(local, names, settings)) {
            Object o = byToken.get(t);
            if (o != null) out.add(o);
        }
        return out;
    }

    /** server pack name -> its model sets ("type: name") a local pack above it replaced, from the last pack load */
    private static volatile java.util.Map<String, List<String>> covered = java.util.Map.of();
    private static java.util.Map<String, List<String>> coveredNext = new java.util.HashMap<>();

    /** ModelPackManager#load: a pack load starts */
    public static synchronized void beginCoverCheck() {
        coveredNext = new java.util.HashMap<>();
        covered = coveredNext;
    }

    /** ModelPackManager#registerResourceSet: a model set replaced one of the same name (the later pack wins) */
    public static synchronized void noteReplaced(File previous, File now, String type, String name) {
        if (previous instanceof ServerPackFile sp && !(now instanceof ServerPackFile)) {
            coveredNext.computeIfAbsent(sp.pack.name(), k -> new ArrayList<>()).add(type + ": " + name);
        }
    }

    /** the model sets of a server pack that a local pack replaced at the last pack load (empty when none) */
    public static synchronized List<String> coveredModels(String packName) {
        return List.copyOf(covered.getOrDefault(packName, List.of()));
    }

    /** stands for a received pack among the scan roots (FIXFileLoader#packScanRoots) */
    static final class Root extends File {
        final VirtualServerPack pack;

        Root(VirtualServerPack pack) {
            super(pack.getFile().getPath());
            this.pack = pack;
        }
    }

    /** a scan root for a received pack (FIXFileLoader#packScanRoots) */
    public static File scanRoot(FIXModelPack pack) {
        return new Root((VirtualServerPack) pack);
    }

    /** NGTFileLoader#findFile: when {@code root} stands for a received pack, its files are added and true returned */
    public static boolean scanIfServerPack(File root, ScanResult result, FileMatcher... matchers) {
        if (!(root instanceof Root r)) return false;
        r.pack.scan(result, matchers);
        return true;
    }

    public static boolean isDownloading() {
        return downloading;
    }

    static void setDownloading(boolean b) {
        downloading = b;
    }

    public static boolean isVirtual(FIXModelPack pack) {
        return pack instanceof VirtualServerPack;
    }

    /**
     * on a dedicated server, the packs of rtm_server_packs/ in name order, top (highest priority) first, as clients get
     * them (not the ones turned off, ServerPackService#isDisabled)
     */
    public static List<File> serverFolderPacks() {
        if (dev.architectury.platform.Platform.getEnv() != net.fabricmc.api.EnvType.SERVER) {
            return Collections.emptyList();
        }
        File[] items = ServerPackRepository.folder().toFile().listFiles();
        if (items == null) {
            return Collections.emptyList();
        }
        List<File> list = new ArrayList<>();
        for (File f : items) {
            if ((f.isDirectory() || PackFileNames.hasArchiveExtension(f.getName())) && !ServerPackService.isDisabled(f.getName())) {
                list.add(f);
            }
        }
        list.sort(Comparator.comparing(File::getName));
        return list;
    }

    /** NGTFileLoader#findFile: the files of the received packs, after (= above) every other pack */
    public static void scanActive(ScanResult result, FileMatcher... matchers) {
        List<VirtualServerPack> packs = new ArrayList<>(active);
        Collections.reverse(packs); // lowest priority first, as the scan roots are
        for (VirtualServerPack p : packs) {
            p.scan(result, matchers);
        }
    }

    public static boolean isServerPackFile(File f) {
        return f instanceof ServerPackFile;
    }

    public static java.io.InputStream open(File f) throws java.io.IOException {
        ServerPackFile sf = (ServerPackFile) f;
        return sf.pack.open(sf);
    }

    static List<String> names(List<VirtualServerPack> packs) {
        return Arrays.asList(packs.stream().map(VirtualServerPack::name).toArray(String[]::new));
    }
}
