package tw.com.c_trec.rtmr.modelpack;

import jp.ngt.rtm.modelpack.ModelPackException;
import jp.ngt.rtm.modelpack.ModelPackManager;

import java.util.Collections;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.regex.Pattern;

/**
 * Whether a pack script (with its //include files) creates something that stays when the script is dropped and would be
 * there twice when it runs again: display lists and textures of its own, threads, event listeners. Code a script reads
 * and evaluates by itself cannot be seen here and counts as such.
 */
final class ScriptLeftovers {
    private static final Pattern CREATES = Pattern.compile("generateGLList|generateVAO|generateVBO|generateVA\\b"
            + "|glGen(Lists|Textures|Buffers)|DynamicTexture|\\bThread\\b|\\bTimer\\b|Executor|EVENT_BUS"
            + "|\\bgetScript\\s*\\(|\\beval\\s*\\(");

    /** weak keys: a text is dropped with the pack load that read it */
    private static final Map<String, Boolean> BY_TEXT = Collections.synchronizedMap(new WeakHashMap<>());

    private ScriptLeftovers() {
    }

    /** {@code script}: the path of a script that has run */
    static boolean of(String script) {
        String source;
        try {
            source = ModelPackManager.INSTANCE.getScript(script);
        } catch (ModelPackException e) {
            // the pack file went away after the script ran: what it does is unknown, and it could not run again
            return true;
        }
        return BY_TEXT.computeIfAbsent(source, text -> CREATES.matcher(text).find());
    }
}
