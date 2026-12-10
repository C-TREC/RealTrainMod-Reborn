package tw.com.c_trec.rtmr.train.control;

import java.util.HashMap;
import java.util.Map;

/** Per control car bookkeeping of the arbitration (server, not saved); made when an automatic system first takes part. */
public final class ControlRuntime {
    /**
     * AUTOMATIC channels the driver took over from (Train/driverOverridesAuto): id -> since of the activation taken over;
     * the channel counts again once it is activated anew (released / stopped asking, then asking again)
     */
    final Map<String, Long> suspended = new HashMap<>();
    /** pull channels: since when each one has been asking */
    final Map<String, Long> pullSince = new HashMap<>();
    int lastLever;

    public ControlRuntime(int lever) {
        this.lastLever = lever;
    }
}
