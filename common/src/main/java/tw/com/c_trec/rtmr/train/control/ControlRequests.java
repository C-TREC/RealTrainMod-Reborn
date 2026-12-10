package tw.com.c_trec.rtmr.train.control;

import tw.com.c_trec.rtmr.api.train.TrainControl.Command;
import tw.com.c_trec.rtmr.api.train.TrainControl.Kind;

import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** The pushed requests kept on one car (server, not saved); its formation's control car reads them every tick. */
public final class ControlRequests {
    private record Request(Kind kind, Command command, long expireAt, long since) {
    }

    private final Map<String, Request> requests = new LinkedHashMap<>();

    /**
     * @param ttl ticks, &lt;= 0: until released
     * @param since when the channel became active (a request continuing the channel's earlier one keeps it)
     */
    void put(String id, Kind kind, Command command, int ttl, long now, long since) {
        this.requests.put(id, new Request(kind, command, ttl > 0 ? now + ttl : Long.MAX_VALUE, since));
    }

    /** when the channel's request (still valid) became active, -1 when it has none */
    long sinceOf(String id, long now) {
        Request r = this.requests.get(id);
        return r != null && r.expireAt() > now ? r.since() : -1L;
    }

    boolean remove(String id) {
        return this.requests.remove(id) != null;
    }

    public boolean isEmpty() {
        return this.requests.isEmpty();
    }

    /** drops the expired requests and adds the others to {@code out} */
    void collect(long now, List<ControlArbiter.Entry> out) {
        for (Iterator<Map.Entry<String, Request>> it = this.requests.entrySet().iterator(); it.hasNext(); ) {
            Map.Entry<String, Request> e = it.next();
            Request r = e.getValue();
            if (r.expireAt() <= now) {
                it.remove();
            } else {
                out.add(new ControlArbiter.Entry(e.getKey(), r.kind(), r.command(), r.since()));
            }
        }
    }
}
