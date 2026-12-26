package tw.com.c_trec.rtmr.modelpack;

import com.anatawa12.fixRtm.scripting.nashorn.CompiledImportedScriptCache;
import jp.ngt.rtm.RTMConfig;
import jp.ngt.rtm.RTMCore;
import jp.ngt.rtm.modelpack.ModelPackManager;
import jp.ngt.rtm.modelpack.modelset.ModelSetBase;
import jp.ngt.rtm.modelpack.modelset.ModelSetTrain;
import jp.ngt.rtm.modelpack.modelset.ResourceSet;
import jp.ngt.rtm.render.ModelObject;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import tw.com.c_trec.rtmr.ngtlib.world.FakeWorldLevel;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * Gives the scripts, the model and the display lists of a model set back when nothing has used the set for a while.
 * With {@link LazyConstruct} a set is built when it is first needed; without this, every model ever met in a session
 * stays built until the game is closed.
 * <p>
 * The set in the model lists is replaced by a new one that waits for its first use again (same config), and the built
 * one is left to the garbage collector. So nothing that still has the built set - a screen, a variable of another
 * script - can find it emptied, and if the model is needed again while the built set still exists, the new set takes
 * over its scripts and model instead of building them a second time ({@link #takeOver}).
 * <p>
 * The variables of the render, sound and GUI scripts start afresh when the model is built again, as they do when the game
 * is started again. A server script stays as it is: in single-player its variables may be part of how a machine works.
 * Models whose scripts create something that would outlive them ({@link ScriptLeftovers}) are never unloaded.
 * How long that is: {@link RTMConfig#idleModelUnloadMinutes}.
 */
@Environment(EnvType.CLIENT)
public final class IdleModelUnload {
    private static final long SWEEP_MS = 10_000L;

    /** the sets built on first use; guarded by itself */
    private static final List<Built> BUILT = new ArrayList<>();
    private static long nextSweep;
    private static int unloaded, takenOver;

    private static final class Built {
        /** weak: a set replaced by a pack reload is not kept */
        final WeakReference<ModelSetBase<?>> set;
        long idleSince = System.currentTimeMillis();

        Built(ModelSetBase<?> set) {
            this.set = new WeakReference<>(set);
        }
    }

    private IdleModelUnload() {
    }

    /** the thread that built {@code set}, for its first use */
    static void built(ResourceSet<?> set) {
        if (!(set instanceof ModelSetBase<?> model) || !unloadable(model)) return;
        synchronized (BUILT) {
            BUILT.add(new Built(model));
        }
    }

    /** a set class of an add-on may keep what only its own constructor knows */
    private static boolean unloadable(ModelSetBase<?> set) {
        return set.getClass().getPackage() == ModelSetBase.class.getPackage() && !leavesSomething(set);
    }

    private static boolean leavesSomething(ModelSetBase<?> set) {
        for (String script : set.scriptPaths()) {
            if (ScriptLeftovers.of(script)) return true;
        }
        if (leavesSomething(set.modelObj)) return true;
        if (set instanceof ModelSetTrain train && train.bogieModels != null) {
            for (ModelObject bogie : train.bogieModels) {
                if (leavesSomething(bogie)) return true;
            }
        }
        return false;
    }

    private static boolean leavesSomething(ModelObject model) {
        return model != null && model.renderer.getScriptPath() != null && ScriptLeftovers.of(model.renderer.getScriptPath());
    }

    /** the owner of a ResourceState is part of the world being played, on the client or on the integrated server */
    private static boolean inWorld(Object owner) {
        if (owner instanceof Entity entity) return !entity.isRemoved() && isPlayed(entity.level());
        if (owner instanceof BlockEntity block) {
            Level level = block.getLevel();
            // no level yet: just read from a chunk
            return level == null || !block.isRemoved() && isPlayed(level);
        }
        return true;
    }

    private static boolean isPlayed(Level level) {
        // the blocks of a miniature are in a small world of their own
        if (level instanceof FakeWorldLevel fake) return isPlayed(fake.getFakeWorld().world);
        Minecraft mc = Minecraft.getInstance();
        return level.isClientSide ? level == mc.level : level.getServer() == mc.getSingleplayerServer();
    }

    /** {@code set} is to be built: true when it took over the content of the set it replaced */
    static boolean takeOver(ResourceSet<?> set) {
        if (!(set instanceof ModelSetBase<?> model)) return false;
        ModelSetBase<?> old = model.use.takeOver();
        if (old == null) return false;
        model.takeFrom(old);
        synchronized (BUILT) {
            ++takenOver;
        }
        return true;
    }

    /** client thread, every tick */
    public static void onClientTick() {
        long now = System.currentTimeMillis();
        if (now < nextSweep) return;
        nextSweep = now + SWEEP_MS;
        // also while nothing is unloaded: who switches it on again does not lose what was in use a moment ago
        sweep(now, delay());
    }

    static long delay() {
        int minutes = RTMConfig.idleModelUnloadMinutes;
        return minutes == 0 ? Long.MAX_VALUE : TimeUnit.MINUTES.toMillis(minutes);
    }

    /** client thread: unloads what nothing has used for {@code delay} milliseconds */
    static void sweep(long now, long delay) {
        List<ModelSetBase<?>> idle = new ArrayList<>();
        int count;
        synchronized (BUILT) {
            for (Iterator<Built> it = BUILT.iterator(); it.hasNext(); ) {
                Built b = it.next();
                ModelSetBase<?> set = b.set.get();
                if (set == null) {
                    it.remove();
                } else if (set.use.inUse(IdleModelUnload::inWorld)) {
                    b.idleSince = now;
                } else if (now - b.idleSince >= delay) {
                    it.remove();
                    // faces a player of an opened single-player world sent are not sent a second time
                    if (!set.hasReceivedColFaces()) idle.add(set);
                }
            }
        }
        // a set that a pack reload replaced is not listed any more
        idle.removeIf(set -> !ModelPackManager.INSTANCE.replaceIdleSet(set));
        if (idle.isEmpty()) return;
        synchronized (BUILT) {
            unloaded += idle.size();
            count = unloaded;
        }
        Util.backgroundExecutor().execute(CompiledImportedScriptCache.INSTANCE::forgetCompiled);
        RTMCore.LOGGER.info("[RTM memory] unloaded {} models nothing has used for {} s ({} so far)", idle.size(), delay / 1000L, count);
    }

    public static String summary() {
        synchronized (BUILT) {
            return String.format("[RTM memory] idle model unload %s: %d models built and watched, %d unloaded, %d taken over again",
                    RTMConfig.idleModelUnloadMinutes == 0 ? "off" : "on", BUILT.size(), unloaded, takenOver);
        }
    }
}
