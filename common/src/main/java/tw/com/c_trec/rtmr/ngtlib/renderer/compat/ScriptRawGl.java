package tw.com.c_trec.rtmr.ngtlib.renderer.compat;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.resources.ResourceLocation;

import java.util.Collections;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.regex.Pattern;

/**
 * whether a pack script (with its //include files) calls OpenGL functions outside
 * the GL11 emulation - LWJGL classes other than GL11 (GL12.., GL11C, ARB / EXT / NV / AMD / KHR, Java.type of an LWJGL
 * class). Such calls change or read GL state the batching cannot see, so PartsRenderer draws the pending batched draws
 * before every call of that script and batches nothing while it runs. Constants (GL12.GL_RESCALE_NORMAL ...) do not
 * count. A script that cannot be read counts as using raw GL.
 */
@Environment(EnvType.CLIENT)
public final class ScriptRawGl {
    private ScriptRawGl() {
    }

    private static final Pattern RAW = Pattern.compile(
            "\\bGL(1[2-9]|[2-4][0-9])C?\\s*\\.\\s*gl[A-Z]"
                    + "|\\bGL11C\\s*\\.\\s*gl[A-Z]"
                    + "|\\b(ARB|EXT|NV|AMD|KHR)[A-Za-z0-9_]*\\s*\\.\\s*gl[A-Z]"
                    + "|org\\s*\\.\\s*lwjgl\\s*\\.\\s*opengl\\s*\\.\\s*(GL(1[2-9]|[2-4][0-9])|GL11C|ARB|EXT|NV|AMD|KHR)[A-Za-z0-9_]*\\s*\\.\\s*gl[A-Z]"
                    + "|Java\\s*\\.\\s*type\\s*\\(\\s*[\"']org\\.lwjgl"
                    + "|\\bGLContext\\b|\\bGL\\s*\\.\\s*getCapabilities");

    /**
     * the answer for a script text: every model set of a script asks, and the pattern takes milliseconds on a long
     * script. Weak keys: a text is dropped with the pack load that read it.
     */
    private static final Map<String, Boolean> BY_TEXT = Collections.synchronizedMap(new WeakHashMap<>());

    public static boolean uses(ResourceLocation script) {
        try {
            String src = jp.ngt.rtm.modelpack.ModelPackManager.INSTANCE.getScript(script.toString());
            return src == null || BY_TEXT.computeIfAbsent(src, text -> RAW.matcher(text).find());
        } catch (Throwable e) {
            // pack data: an unreadable script or one including itself (StackOverflowError) counts as raw GL
            return true;
        }
    }
}
