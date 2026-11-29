package tw.com.c_trec.rtmr.train;

/**
 * Server side: where an RTM vehicle was at the end of its last ticks (newest first), for
 * {@link VehicleInteractReach} (a client draws vehicles some ticks behind the server). A ring of
 * {@link #SIZE} positions, written once per server tick of the vehicle (EntityVehicleBase#onVehicleUpdate).
 */
public final class VehicleTrail {
    public static final int SIZE = 24;

    private final double[] xyz = new double[SIZE * 3];
    private int head = -1;
    private int count;

    public void record(double x, double y, double z) {
        this.head = (this.head + 1) % SIZE;
        int i = this.head * 3;
        this.xyz[i] = x;
        this.xyz[i + 1] = y;
        this.xyz[i + 2] = z;
        if (this.count < SIZE) {
            ++this.count;
        }
    }

    /** how many positions are kept (at most {@link #SIZE}) */
    public int size() {
        return this.count;
    }

    /** the position n ticks ago (0 = the last recorded), into out[0..2]; false when not kept */
    public boolean get(int n, double[] out) {
        if (n < 0 || n >= this.count) {
            return false;
        }
        int i = ((this.head - n) % SIZE + SIZE) % SIZE * 3;
        out[0] = this.xyz[i];
        out[1] = this.xyz[i + 1];
        out[2] = this.xyz[i + 2];
        return true;
    }
}
