package tw.com.c_trec.rtmr.compat.pack;

import com.anatawa12.fixRtm.io.FIXFileLoader;
import com.anatawa12.fixRtm.io.FIXModelPack;
import tw.com.c_trec.rtmr.ngtlib.renderer.PackGLTracker;
import jp.ngt.ngtlib.util.NGTUtil;
import jp.ngt.rtm.RTMCore;
import jp.ngt.rtm.modelpack.ModelPackManager;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.resources.ResourceLocation;

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * port addition (pack manager): client side of {@link RtmPackManager} reloads (see its class comment).
 */
@Environment(EnvType.CLIENT)
public final class PackReloadClient implements RtmPackManager.Platform {
    private PackReloadClient() {
    }

    /** C2S notice: a joined client reloaded its packs and asks for the server's model list again */
    public static final String REQUEST_MODEL_SETS = RtmPackManager.REQUEST_MODEL_SETS;
    /** first names listed in chat; the full list goes to latest.log */
    private static final int NOTICE_NAMES = 5;
    /** dev self-tests: complete server lists received, missing notices shown, missing sets of the last list */
    public static volatile int listCompleteCount, missingNoticeCount, lastMissingCount;

    /**
     * fixRTM SentAllModels (a complete model list from the server arrived): states resolve again once; model sets the
     * server uses that are not installed here are noticed in chat (count + first names, full list in the log).
     */
    public static void onServerModelListComplete() {
        Minecraft mc = Minecraft.getInstance();
        mc.execute(() -> {
            ModelPackManager.INSTANCE.resolveEpoch++;
            ++listCompleteCount;
            java.util.List<String> missing = ModelPackManager.INSTANCE.missingSmpNames();
            lastMissingCount = missing.size();
            if (missing.isEmpty() || mc.player == null) return;
            ++missingNoticeCount;
            RTMCore.LOGGER.warn("[packmgr] {} model set(s) used by the server are not installed here:", missing.size());
            for (String s : missing) RTMCore.LOGGER.warn("[packmgr]   {}", s);
            String first = String.join(", ", missing.subList(0, Math.min(NOTICE_NAMES, missing.size())))
                    + (missing.size() > NOTICE_NAMES ? ", ..." : "");
            mc.player.sendSystemMessage(net.minecraft.network.chat.Component.translatable("rtm.packmgr.missing", missing.size(), first)
                    .withStyle(net.minecraft.ChatFormatting.YELLOW));
        });
    }

    public static void register() {
        RtmPackManager.setClientPlatform(new PackReloadClient());
    }

    @Override
    public EnvType side() {
        return EnvType.CLIENT;
    }

    /**
     * On the client thread; with an integrated server the commit itself runs on the server thread while the client
     * thread waits, so neither thread reads the model set maps during the swap.
     */
    @Override
    public void commit(Runnable commit) throws Exception {
        Minecraft mc = Minecraft.getInstance();
        CompletableFuture<Void> done = new CompletableFuture<>();
        mc.execute(() -> {
            try {
                IntegratedServer server = mc.getSingleplayerServer();
                if (server != null && server.isRunning() && !server.isSameThread()) {
                    AtomicBoolean ran = new AtomicBoolean();
                    Runnable once = () -> {
                        if (ran.compareAndSet(false, true)) commit.run();
                    };
                    try {
                        server.submit(once).get(60L, TimeUnit.SECONDS);
                    } catch (TimeoutException e) {
                        // the server thread does not answer (stuck tick / shutting down): swap here instead
                        RTMCore.LOGGER.warn("[packmgr] the integrated server did not run the commit within 60 s; committing on the client thread");
                        once.run();
                    }
                } else {
                    commit.run();
                }
                done.complete(null);
            } catch (Throwable t) {
                done.completeExceptionally(t);
            }
        });
        done.get();
    }

    @Override
    public CompletableFuture<Void> afterCommit(int replacedGeneration, Set<FIXModelPack> packsBefore) {
        Minecraft mc = Minecraft.getInstance();
        CompletableFuture<Void> f = new CompletableFuture<>();
        mc.execute(() -> {
            try {
                if (NGTUtil.isSMP()) {
                    // connected to a multiplayer server: its model names mapped to the new local sets
                    ModelPackManager.INSTANCE.rebuildSmpMaps();
                    // and ask the server for its current list (server rate-limits it): missing sets are noticed again
                    if (mc.getConnection() != null) {
                        RTMCore.NETWORK_WRAPPER.sendToServer(new jp.ngt.rtm.network.PacketNotice(jp.ngt.rtm.network.PacketNotice.Side_SERVER, REQUEST_MODEL_SETS));
                    }
                }
                int lists = PackGLTracker.retireUpTo(replacedGeneration);
                Set<FIXModelPack> now = Collections.newSetFromMap(new IdentityHashMap<>());
                now.addAll(FIXFileLoader.INSTANCE.getAllModelPacks());
                boolean changed = !now.equals(packsBefore);
                RTMCore.LOGGER.info("[packmgr] generation {} replaced: {} display lists deleted, pack files {}",
                        replacedGeneration, lists, changed ? "changed" : "unchanged");
                if (!changed) {
                    f.complete(null);
                    return;
                }
                RTMPackResources old = RTMPackSource.rebuild();
                int released = 0;
                if (old != null) {
                    Set<String> gone = old.servedKeys();
                    gone.removeAll(RTMPackSource.resources().servedKeys());
                    for (String key : gone) {
                        ResourceLocation rl = ResourceLocation.tryParse(key);
                        if (rl != null && mc.getTextureManager().getTexture(rl, null) != null) {
                            mc.getTextureManager().release(rl);
                            ++released;
                        }
                    }
                }
                RTMCore.LOGGER.info("[packmgr] {} textures of removed packs released; reloading resources", released);
                mc.reloadResourcePacks().whenComplete((v, t) -> {
                    if (t != null) RTMCore.LOGGER.error("[packmgr] resource reload", t);
                    f.complete(null);
                });
            } catch (Throwable t) {
                f.completeExceptionally(t);
            }
        });
        // port (async pack textures): with rtm.cfg Model / preloadTextures the new packs' model textures are preloaded
        // in the background once the resources (and the bridge serving the new packs) are reloaded
        f.whenComplete((v, t) -> PackTextures.preloadInBackground());
        return f;
    }

    @Override
    public boolean canDropCurrentSets() {
        Minecraft mc = Minecraft.getInstance();
        return mc.level == null && mc.getSingleplayerServer() == null && mc.getConnection() == null;
    }

    @Override
    public void execute(Runnable r) {
        Minecraft.getInstance().execute(r);
    }
}
