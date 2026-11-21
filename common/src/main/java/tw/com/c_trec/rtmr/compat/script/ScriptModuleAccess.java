package tw.com.c_trec.rtmr.compat.script;

import jp.ngt.rtm.libs.nashorn.api.scripting.RtmModuleReads;

/**
 * Before the first script runs: the Nashorn module reads the Mixin module and RTM's, whose classes the code of
 * {@link tw.com.c_trec.rtmr.mixin.NashornContextMixin} in Nashorn's Context uses (Forge: Nashorn is a named module of the game
 * layer; Fabric: class path, nothing to do).
 */
public final class ScriptModuleAccess {
    private static boolean done;

    private ScriptModuleAccess() {
    }

    public static synchronized void init() {
        if (done) return;
        done = true;
        RtmModuleReads.addReads(org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable.class.getModule());
        RtmModuleReads.addReads(ScriptModuleAccess.class.getModule());
    }
}
