package tw.com.c_trec.rtmr.forge.compat.projectred;

/** A ProjectRed part that carries a signal (red alloy / insulated wire, bundled cable), see {@link ProjectRedWires}. */
public interface SignalWire {
    /** computes the signal again from what is around the wire, and passes a change on */
    void rtmr$recalculate();
}
