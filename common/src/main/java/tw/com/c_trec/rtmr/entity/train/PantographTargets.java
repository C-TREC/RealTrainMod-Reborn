package tw.com.c_trec.rtmr.entity.train;

import jp.ngt.rtm.entity.train.EntityTrainBase;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Extension point for add-ons: wires other than RTM's own ({@link jp.ngt.rtm.electric.WireManager}) that a train's
 * pantographs reach. A provider answers, for pantograph {@code index} of a train, the movement it should take and how far
 * that wire is from the pantograph head; {@link EntityTrainBase#getPantographMaxHeight} takes the nearer of RTM's own
 * wire and the providers' wires. The merged target is also kept as a float in
 * {@link jp.ngt.rtm.entity.vehicle.EntityVehicleBase#pantographTarget}.
 * <p>
 * Client only. Without a registered provider nothing changes: RTM behaves exactly as without this API.
 */
@Environment(EnvType.CLIENT)
public final class PantographTargets {
    /** an add-on's wires */
    public interface Provider {
        /**
         * @param index 0 = front pantograph, 1 = back pantograph (RTM animates two)
         * @return where that pantograph should be, or null when this provider has no wire over it
         */
        @Nullable
        Target target(EntityTrainBase train, int index);
    }

    /**
     * @param movement RTM's pantograph scale: 0 = fully raised .. 1 = lowered (what getPantographMovement returns)
     * @param gap      distance (m) between that wire and the pantograph head, to choose the nearer wire
     */
    public record Target(float movement, double gap) {
    }

    private static final List<Provider> PROVIDERS = new CopyOnWriteArrayList<>();

    private PantographTargets() {
    }

    public static void register(Provider provider) {
        PROVIDERS.add(provider);
    }

    public static void unregister(Provider provider) {
        PROVIDERS.remove(provider);
    }

    public static boolean hasProviders() {
        return !PROVIDERS.isEmpty();
    }

    /** the target with the smallest gap of all providers (null: none of them has a wire there) */
    @Nullable
    public static Target query(EntityTrainBase train, int index) {
        Target best = null;
        for (Provider p : PROVIDERS) {
            Target t;
            try {
                t = p.target(train, index);
            } catch (RuntimeException e) {
                t = null;
            }
            if (t != null && !Float.isNaN(t.movement()) && (best == null || t.gap() < best.gap())) best = t;
        }
        return best;
    }
}
