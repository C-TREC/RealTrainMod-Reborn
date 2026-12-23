package tw.com.c_trec.rtmr.chunk;

/** the chunks of a DistanceManager that hold a ticket with a time limit (implemented by a mixin) */
public interface DistanceManagerBookkeeping {
    int rtmr$timedChunks();

    /** this chunk is among those purgeStaleTickets walks */
    boolean rtmr$isTimed(long pos);
}
