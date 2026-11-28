package tw.com.c_trec.rtmr.devtest;

import jp.ngt.rtm.RTMCore;

import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * The only link from the game code to the dev self tests / measurement tools (common/src/dev, left out of the release
 * jars): each place that registered a test calls {@link #site} with its name instead, at the same point of the start-up,
 * so the listeners of the tests keep their order. The dev code ({@code DevSites}) is looked up by name; in a release jar
 * it is missing and every site does nothing.
 */
public final class DevHooks {
    private static final String SITES = "tw.com.c_trec.rtmr.devtest.DevSites";
    private static final Consumer<String> HANDLER = load();

    /** the dedicated server's launch arguments, for the self-test chain's restarts (set by the Fabric entrypoint) */
    public static Supplier<List<String>> launchArguments = () -> List.of("--nogui");

    private DevHooks() {
    }

    @SuppressWarnings("unchecked")
    private static Consumer<String> load() {
        try {
            return (Consumer<String>) Class.forName(SITES).getDeclaredConstructor().newInstance();
        } catch (ClassNotFoundException e) {
            return null; // release jar
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            RTMCore.LOGGER.error("[dev] could not load {}", SITES, e);
            return null;
        }
    }

    /** true in a dev run (the dev classes are there) */
    public static boolean present() {
        return HANDLER != null;
    }

    /** registers the dev tests / tools of this place of the start-up (nothing in a release jar) */
    public static void site(String name) {
        if (HANDLER != null) {
            HANDLER.accept(name);
        }
    }
}
