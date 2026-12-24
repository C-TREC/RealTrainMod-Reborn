package tw.com.c_trec.rtmr.util;

import jp.ngt.rtm.RTMCore;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Log lines for something that can go wrong on every tick or frame (a pack that names a missing sound, a renderer
 * that throws): the first of a kind is logged in full, then only every {@link #NOTE_EVERY}th is noted, so the log
 * file does not grow by a line or a stack trace per frame.
 */
public final class RepeatLog {
    private static final int NOTE_EVERY = 1000;
    /** kinds remembered; when more come the counts start again, which bounds the memory and still thins the log */
    private static final int MAX_KINDS = 4096;
    private static final Map<String, AtomicInteger> SEEN = new ConcurrentHashMap<>();

    private RepeatLog() {
    }

    /** how often this kind has come, this time included */
    private static int count(String kind) {
        if (SEEN.size() >= MAX_KINDS && !SEEN.containsKey(kind)) {
            SEEN.clear();
        }
        return SEEN.computeIfAbsent(kind, k -> new AtomicInteger()).incrementAndGet();
    }

    /** a message that is its own kind */
    public static void info(String message) {
        info(message, message);
    }

    public static void info(String kind, String message) {
        int n = count(kind);
        if (n == 1) {
            RTMCore.LOGGER.info("{} (repeats are not logged)", message);
        } else if (n % NOTE_EVERY == 0) {
            RTMCore.LOGGER.info("{} (happened {} times)", message, n);
        }
    }

    public static void warn(String kind, String message, Throwable cause) {
        int n = count(kind);
        if (n == 1) {
            RTMCore.LOGGER.warn("{} (repeats are not logged)", message, cause);
        } else if (n % NOTE_EVERY == 0) {
            RTMCore.LOGGER.warn("{} (happened {} times)", message, n);
        }
    }

    /** kind: what failed, without the parts that change from one frame to the next */
    public static void error(String kind, String message, Throwable cause) {
        int n = count(kind);
        if (n == 1) {
            RTMCore.LOGGER.error("{} (repeats are not logged)", message, cause);
        } else if (n % NOTE_EVERY == 0) {
            RTMCore.LOGGER.warn("{} (happened {} times): {}", message, n, cause.toString());
        }
    }
}
