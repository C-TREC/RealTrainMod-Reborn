package tw.com.c_trec.rtmr.modelpack;

import jp.ngt.rtm.modelpack.modelset.ModelSetBase;
import jp.ngt.rtm.modelpack.modelset.ModelSetTrain;
import jp.ngt.rtm.modelpack.modelset.ResourceSet;
import jp.ngt.rtm.render.ModelObject;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.world.phys.Vec3;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import tw.com.c_trec.rtmr.ngtlib.renderer.model.GeometryRelease;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.concurrent.locks.LockSupport;

/**
 * Has the geometry of the models around the player in memory before they are first drawn.
 * <p>
 * The arrays of a model nothing uses are in a file ({@link GeometryRelease}); compiling its display lists reads them
 * back, which would happen on the render thread the first time the model is on screen. The client knows the model of
 * an object as soon as the object exists for it - a train that entered the tracking range, a signal in a chunk that
 * just arrived - which is before it is drawn ({@code ResourceState#onResolved}). From then on a background thread
 * reads the arrays of that model at once and keeps them in memory until its display lists are compiled or the object
 * is gone. When several models wait, the one whose object will reach the player first is read first
 * ({@link ModelApproach}).
 */
@Environment(EnvType.CLIENT)
public final class ModelWarmup {
    private static final Logger LOGGER = LoggerFactory.getLogger("RTM memory");
    private static final long CYCLE_MS = 250L;

    /** guarded by itself; the sets are held weakly, so a set replaced by a pack reload is not kept */
    private static final Map<ModelSetBase<?>, Request> REQUESTS = new WeakHashMap<>();
    private static Thread thread;

    private ModelWarmup() {
    }

    private static final class Request {
        /** the entities / block entities using the set */
        final ModelApproach approach = new ModelApproach();
        long preparedAt; // 0 = not yet
    }

    private record Job(ModelSetBase<?> set, Request request, double secondsAway) {
    }

    /** any thread: {@code owner} (an entity, a block entity, or null for an item or a screen) uses {@code set} */
    public static void known(ResourceSet<?> set, Object owner) {
        if (!(set instanceof ModelSetBase<?> model) || !GeometryRelease.releasesIdle()) return;
        if (owner != null && ModelApproach.isGone(owner)) return;
        synchronized (REQUESTS) {
            Request r = REQUESTS.get(model);
            boolean added = r == null;
            if (added) {
                r = new Request();
                REQUESTS.put(model, r);
            }
            if (owner != null) added |= r.approach.add(owner);
            if (thread == null) {
                thread = new Thread(ModelWarmup::run, "RTM model warm-up");
                thread.setDaemon(true);
                thread.setPriority(Thread.NORM_PRIORITY - 1);
                thread.start();
            } else if (added) {
                // read at once: the object may be on screen within a frame or two
                LockSupport.unpark(thread);
            }
        }
    }

    private static void run() {
        List<Job> jobs = new ArrayList<>();
        long keep = Math.max(CYCLE_MS, GeometryRelease.delayMillis() / 3L);
        while (true) {
            LockSupport.parkNanos(CYCLE_MS * 1_000_000L);
            if (Thread.interrupted()) return;
            if (!GeometryRelease.releasesIdle()) continue;
            jobs.clear();
            collect(jobs, System.currentTimeMillis(), keep);
            jobs.sort(Comparator.comparingDouble(Job::secondsAway));
            for (Job job : jobs) {
                try {
                    prepare(job.set);
                } catch (RuntimeException e) {
                    // the spill file cannot be read: the render thread reports the same when it needs the model;
                    // reading ahead ends here
                    LOGGER.error("[RTM memory] model warm-up stopped at {}", job.set.getConfig().getName(), e);
                    return;
                }
                job.request.preparedAt = System.currentTimeMillis();
            }
        }
    }

    /** the requests due now: never read, or read {@code keep} ago with an object of the client still using the set */
    private static void collect(List<Job> jobs, long now, long keep) {
        Vec3 eye = ModelApproach.playerPosition();
        synchronized (REQUESTS) {
            for (Iterator<Map.Entry<ModelSetBase<?>, Request>> it = REQUESTS.entrySet().iterator(); it.hasNext(); ) {
                Map.Entry<ModelSetBase<?>, Request> entry = it.next();
                ModelSetBase<?> set = entry.getKey();
                Request r = entry.getValue();
                if (set == null) continue;
                ModelApproach.Sighting seen = r.approach.look(eye, now);
                if (r.preparedAt != 0L && !seen.present()) {
                    if (!seen.waiting()) it.remove();
                    continue;
                }
                if (r.preparedAt != 0L && now - r.preparedAt < keep) continue;
                jobs.add(new Job(set, r, seen.secondsAway()));
            }
        }
    }

    private static void prepare(ModelSetBase<?> set) {
        if (set.modelObj != null) GeometryRelease.prepare(set.modelObj.model);
        if (set instanceof ModelSetTrain train && train.bogieModels != null) {
            for (ModelObject bogie : train.bogieModels) {
                if (bogie != null) GeometryRelease.prepare(bogie.model);
            }
        }
    }
}
