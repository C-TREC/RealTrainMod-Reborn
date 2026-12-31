package tw.com.c_trec.rtmr.train;

/**
 * Which moment of the server a client shows, in ticks of the server. Packets come early and late, so it follows the newest
 * tick slowly. Client thread only.
 */
public final class VehicleClock {
    /** how much of the way to the newest tick it goes in a client tick */
    private static final double STEADY = 0.06D;
    /** farther off than this, in ticks, it goes there at once: the server or the client stood still */
    private static final double FAR = 20.0D;

    /** of all vehicles that send the tick of the server: coupled cars keep their distance only when all are shown at one moment */
    public static final VehicleClock SHARED = new VehicleClock(STEADY);

    private final double share;
    private long ticks;
    /** what is to be added to the client's ticks, by the newest packet and as it is used; NaN before the first packet */
    private double target = Double.NaN, offset = Double.NaN;

    VehicleClock(double share) {
        this.share = share;
    }

    static VehicleClock steady() {
        return new VehicleClock(STEADY);
    }

    void arrived(long serverTick) {
        this.target = serverTick - this.ticks;
        if (Double.isNaN(this.offset)) this.offset = this.target;
    }

    /** once per client tick, before the vehicles */
    public void tick() {
        ++this.ticks;
        double off = this.target - this.offset;
        this.offset += Math.abs(off) > FAR ? off : off * this.share;
    }

    /** the connection has ended: another server counts from another tick */
    public void clear() {
        this.target = this.offset = Double.NaN;
    }

    /** NaN before the first packet */
    double now() {
        return this.ticks + this.offset;
    }

    /** the tick of the server that belongs to something that has just come without one */
    long newest() {
        return Double.isNaN(this.target) ? this.ticks : this.ticks + (long) this.target;
    }
}
