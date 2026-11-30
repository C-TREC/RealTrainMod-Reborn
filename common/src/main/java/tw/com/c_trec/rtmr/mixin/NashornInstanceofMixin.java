package tw.com.c_trec.rtmr.mixin;

import jdk.dynalink.beans.StaticClass;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import tw.com.c_trec.rtmr.compat.script.LegacyInstanceof;

/** {@code instanceof} of pack scripts with the 1.12 answer for legacy blocks and marker classes; see {@link LegacyInstanceof}. */
@Mixin(targets = "jp.ngt.rtm.libs.nashorn.internal.runtime.ScriptRuntime", remap = false)
public abstract class NashornInstanceofMixin {
    @Inject(method = "INSTANCEOF", at = @At("HEAD"), cancellable = true, remap = false)
    private static void rtm$legacyInstanceof(Object obj, Object clazz, CallbackInfoReturnable<Boolean> cir) {
        if (clazz instanceof StaticClass sc) {
            Boolean r = LegacyInstanceof.test(sc.getRepresentedClass(), obj);
            if (r != null) {
                cir.setReturnValue(r);
            }
        }
    }
}
