package tw.com.c_trec.rtmr.forge.compat.projectred;

import java.util.List;

/** CB Multipart's block entity as {@link ProjectRedWires} uses it. */
public interface SignalWireTile {
    /** the wires among its parts */
    List<SignalWire> rtmr$signalWires();
}
