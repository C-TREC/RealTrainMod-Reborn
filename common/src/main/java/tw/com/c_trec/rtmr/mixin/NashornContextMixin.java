package tw.com.c_trec.rtmr.mixin;

import tw.com.c_trec.rtmr.compat.script.LegacyClassAliases;
import tw.com.c_trec.rtmr.compat.script.ScriptClassLookup;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Lets pack scripts name legacy (1.7.10 / 1.12.2 / LWJGL2) classes; see {@link LegacyClassAliases}. */
@Mixin(targets = "jp.ngt.rtm.libs.nashorn.internal.runtime.Context", remap = false)
public abstract class NashornContextMixin {
    @Inject(method = "findClass", at = @At("HEAD"), cancellable = true, remap = false)
    private void rtm$legacyAlias(String fullName, CallbackInfoReturnable<Class<?>> cir) {
        Class<?> alias = LegacyClassAliases.resolve(fullName);
        if (alias != null) {
            cir.setReturnValue(alias);
        }
    }

    /** The class loader lookup of findClass, with names that are known to be missing answered without Knot. */
    @Redirect(method = "findClass", remap = false, at = @At(value = "INVOKE", remap = false,
            target = "Ljava/lang/Class;forName(Ljava/lang/String;ZLjava/lang/ClassLoader;)Ljava/lang/Class;"))
    private Class<?> rtm$forName(String name, boolean initialize, ClassLoader loader) throws ClassNotFoundException {
        return ScriptClassLookup.forName(name, initialize, loader);
    }
}
