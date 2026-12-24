package tw.com.c_trec.rtmr.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import tw.com.c_trec.rtmr.compat.script.ScriptStreams;

import java.io.OutputStream;
import java.io.PrintWriter;

/**
 * The System.err writers every script engine's error manager and options make: one for all engines, see
 * {@link ScriptStreams}. (The context's own pair is in {@link NashornContextMixin}.)
 */
@Mixin(targets = {"jp.ngt.rtm.libs.nashorn.internal.runtime.ErrorManager", "jp.ngt.rtm.libs.nashorn.internal.runtime.options.Options"}, remap = false)
public abstract class NashornStreamsMixin {
    @Redirect(method = {"<init>()V", "<init>(Ljava/lang/String;)V"}, remap = false,
            at = @At(value = "NEW", remap = false, target = "java/io/PrintWriter"))
    private static PrintWriter rtm$sharedWriter(OutputStream stream, boolean autoFlush) {
        return ScriptStreams.autoFlushWriter(stream);
    }
}
