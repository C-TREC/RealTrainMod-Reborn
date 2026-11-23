package tw.com.c_trec.rtmr.api;

import jp.ngt.rtm.RTMCore;

import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Set;

/**
 * Add-on extension point: RTM's built-in steelmaking (enabled by default; RTM never disables it by itself). An add-on
 * that brings its own steel calls {@link #disable(String)} once at initialization (both sides). While disabled:
 * <ul>
 * <li>the puddling furnace: stirring hot pig iron with the paddle never turns it into steel (the player gets a chat
 * message instead of "you got steel"),</li>
 * <li>the converter: the crowbar does not build one (chat message), and existing converters neither take in liquid pig
 * iron nor react (no liquid steel comes out; one that had already finished still pours what it made),</li>
 * <li>breaking a built converter still refunds its steel blocks' ingots (that steel existed before).</li>
 * </ul>
 * Pig iron (blast furnace / hot stove), coke and the other machines are not affected; recipes are data pack JSON
 * (an add-on disables fire_brick / hot_stove_brick / bellows etc. through its own data pack).
 */
public final class RtmSteelmaking {
    private RtmSteelmaking() {
    }

    private static final Set<String> DISABLED_BY = Collections.synchronizedSet(new LinkedHashSet<>());

    /** disables RTM's built-in steelmaking; {@code modId} (the add-on) is named in the messages and the log */
    public static void disable(String modId) {
        if (modId == null || modId.isEmpty()) {
            throw new IllegalArgumentException("modId");
        }
        if (DISABLED_BY.add(modId)) {
            RTMCore.LOGGER.info("[RTM] built-in steelmaking (puddling furnace, converter) disabled by {}", modId);
        }
    }

    /** undoes {@link #disable} of this add-on (enabled again when no add-on disables it) */
    public static void enable(String modId) {
        DISABLED_BY.remove(modId);
    }

    /** true (default) unless an add-on disabled it */
    public static boolean isEnabled() {
        return DISABLED_BY.isEmpty();
    }

    /** the add-ons that disabled it, comma separated ("" when enabled) */
    public static String disabledBy() {
        synchronized (DISABLED_BY) {
            return String.join(", ", DISABLED_BY);
        }
    }
}
