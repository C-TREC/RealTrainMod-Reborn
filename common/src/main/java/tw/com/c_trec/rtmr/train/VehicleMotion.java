package tw.com.c_trec.rtmr.train;

import jp.ngt.ngtlib.math.NGTMath;
import net.minecraft.util.Mth;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayDeque;

/** Where a vehicle or bogie was in the last ticks of the server, from which a client shows it a few ticks later. Client thread only. */
public final class VehicleMotion {
    private static final int KEPT = 16;

    public record Place(double x, double y, double z, float yaw, float pitch, float roll) {
        private Place to(Place next, float part) {
            return new Place(this.x + (next.x - this.x) * part, this.y + (next.y - this.y) * part, this.z + (next.z - this.z) * part,
                    this.yaw + NGTMath.wrapAngle(next.yaw - this.yaw) * part, this.pitch + (next.pitch - this.pitch) * part, this.roll + (next.roll - this.roll) * part);
        }
    }

    private record Known(long tick, Place place) {
    }

    private final ArrayDeque<Known> known = new ArrayDeque<>();
    private final VehicleClock own;
    private final boolean canShare;
    private VehicleClock clock;

    /** for what can be coupled, or is part of it */
    public VehicleMotion() {
        this(VehicleClock.steady(), true);
    }

    /** for a vehicle on its own, with a clock that follows the server faster or slower */
    public VehicleMotion(double share) {
        this(new VehicleClock(share), false);
    }

    private VehicleMotion(VehicleClock own, boolean canShare) {
        this.own = own;
        this.clock = own;
        this.canShare = canShare;
    }

    /** @param isServerTick false: {@code tick} is the age of the entity, as servers before the shared clock send it */
    public void add(long tick, boolean isServerTick, Place place) {
        VehicleClock right = isServerTick && this.canShare ? VehicleClock.SHARED : this.own;
        if (this.clock != right) {
            this.clock = right;
            this.known.clear();
        }
        right.arrived(tick);
        this.keep(tick, place);
    }

    /** what came without a tick */
    public void add(Place place) {
        if (Double.isNaN(this.clock.now())) this.clock.arrived(this.clock.newest());
        this.keep(this.clock.newest(), place);
    }

    private void keep(long tick, Place place) {
        this.known.addLast(new Known(tick, place));
        if (this.known.size() > KEPT) this.known.removeFirst();
    }

    /** once per client tick: the place {@code delay} ticks ago, null while nothing is known of it */
    @Nullable
    public Place next(int delay) {
        if (this.clock == this.own) this.own.tick();
        double shown = this.clock.now() - delay;
        Known before = null;
        for (Known next : this.known) {
            if (next.tick > shown) return before == null ? null : before.place.to(next.place, Mth.clamp((float) ((shown - before.tick) / (next.tick - before.tick)), 0.0F, 1.0F));
            before = next;
        }
        return before == null || Double.isNaN(shown) ? null : before.place;
    }
}
