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
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.client.renderer.texture.MissingTextureAtlasSprite;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.resources.ResourceLocation;
import tw.com.c_trec.rtmr.mixin.client.TextureManagerAccessor;

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Map;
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
        RtmPackManager.setClientPlatform(new PackReloadClient());    }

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

    /**
     * -Drtm.packmgr.resourceReload=full: every pack reload that changed pack files runs Minecraft's resource reload, as
     * before 2026-12-07 (also set by the dev self-test for its comparison runs)
     */
    public static volatile boolean alwaysFullResources = "full".equalsIgnoreCase(System.getProperty("rtm.packmgr.resourceReload"));
    /** the resource step of the last pack reload that changed pack files: "skipped" or "full: <why>" (log, dev self-test) */
    public static volatile String lastResourceReload = "";

    @Override
    public CompletableFuture<Void> afterCommit(int replacedGeneration, Set<FIXModelPack> packsBefore, boolean fullResources) {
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
                RTMPackResources.Snapshot old = RTMPackSource.rebuild();
                RTMPackResources bridge = RTMPackSource.resources();
                int released = 0;
                if (old != null) {
                    Set<String> gone = RTMPackResources.servedKeys(old);
                    gone.removeAll(bridge.servedKeys());
                    for (String key : gone) {
                        ResourceLocation rl = ResourceLocation.tryParse(key);
                        if (rl != null && dropTexture(mc.getTextureManager(), rl)) ++released;
                    }
                }
                // port (resource reload skip, user decision 2026-12-07): when the reload changed only textures that
                // Minecraft's resource reload does not read for anything else, the registered ones among them are loaded
                // again as that reload would (TextureManager#reload: reset, missing-texture entries dropped) instead
                RTMPackResources.Change change = old == null ? null : bridge.changesSince(old);
                String why = old == null ? "first pack list" : fullResources ? "full reload requested"
                        : alwaysFullResources ? "rtm.packmgr.resourceReload=full" : change.fullReason();
                if (why == null) {
                    int reloaded = reloadTextures(mc, change.textures());
                    lastResourceReload = "skipped";
                    RTMCore.LOGGER.info("[packmgr] resource reload skipped: {} changed files ({} textures, {} only RTM reads), {} registered textures reloaded, {} of removed files released",
                            change.changedFiles(), change.textures().size() + change.removedTextures().size(), change.otherFiles(), reloaded, released);
                    f.complete(null);
                    return;
                }
                lastResourceReload = "full: " + why;
                RTMCore.LOGGER.info("[packmgr] {} textures of removed packs released; reloading resources ({})", released, why);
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

    /**
     * a registered texture of a file that is no longer served: released (the next bind loads what is served then); a
     * missing-texture entry is only dropped (TextureManager#release would free the shared missing texture)
     */
    private static boolean dropTexture(TextureManager tm, ResourceLocation rl) {
        AbstractTexture t = tm.getTexture(rl, null);
        if (t == null) return false;
        if (t == MissingTextureAtlasSprite.getTexture()) {
            if (!rl.equals(MissingTextureAtlasSprite.getLocation())) ((TextureManagerAccessor) tm).rtm$getByPath().remove(rl);
        } else {
            tm.release(rl);
        }
        return true;
    }

    /**
     * the registered textures among {@code textures} loaded again from the packs served now, as TextureManager#reload
     * does for every registered texture (render thread): reset with the main executor, a missing-texture entry dropped
     * (the next bind loads it); returns how many
     */
    private static int reloadTextures(Minecraft mc, Set<ResourceLocation> textures) {
        TextureManager tm = mc.getTextureManager();
        Map<ResourceLocation, AbstractTexture> byPath = ((TextureManagerAccessor) tm).rtm$getByPath();
        int n = 0;
        for (ResourceLocation rl : textures) {
            AbstractTexture t = byPath.get(rl);
            if (t == null) continue;
            if (t == MissingTextureAtlasSprite.getTexture()) {
                if (!rl.equals(MissingTextureAtlasSprite.getLocation())) byPath.remove(rl);
            } else {
                t.reset(tm, mc.getResourceManager(), rl, mc);
            }
            ++n;
        }
        return n;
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
