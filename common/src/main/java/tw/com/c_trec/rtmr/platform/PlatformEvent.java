package tw.com.c_trec.rtmr.platform;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * A hook of the loader that the Architectury API does not offer (or offers with another timing). Common code registers
 * listeners; each loader subproject fires the event from its own hook, at the same point the 1.20.4 Fabric code was
 * called (jp.ngt.rtm.platform.fabric: from the Fabric API event of the same name).
 * <p>
 * Listeners added while the event runs take part from the next firing on (same as Fabric's array backed events).
 */
public final class PlatformEvent<T> {
    private final List<T> listeners = new CopyOnWriteArrayList<>();

    public void register(T listener) {
        this.listeners.add(listener);
    }

    /** dev-only (tw.com.c_trec.rtmr.devtest.SelfTestChain): removes a finished self test's listener */
    public void unregister(T listener) {
        this.listeners.remove(listener);
    }

    /** for the loader glue: the listeners in registration order */
    public List<T> listeners() {
        return this.listeners;
    }
}
