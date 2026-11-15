package jp.ngt.rtm.mixin.mtr;

import jp.ngt.rtm.compat.mtr.MtrRailCompat;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * port addition (MTR rail compat): optional hook at the end of MTR's {@code org.mtr.core.data.Data#sync} (MTR 4.0.5,
 * MIT). sync() rebuilds MTR's rail lookup tables after every rail change, on the thread that changed them (MTR's
 * simulation thread, or the server thread without threaded simulation), so the data is consistent here: the compat
 * copies the rails into an immutable snapshot (jp.ngt.rtm.compat.mtr.MtrNetwork). MTR names are not remapped
 * (remap = false); require = 0 and the plugin (applied only with MTR installed) keep RTM working when MTR changes:
 * the compat then falls back to polling MTR's simulators.
 */
@Pseudo
@Mixin(targets = "org.mtr.core.data.Data", remap = false)
public abstract class MtrDataSyncMixin {
    @Inject(method = "sync", at = @At("TAIL"), remap = false, require = 0)
    private void rtm$afterSync(CallbackInfo ci) {
        MtrRailCompat.onDataSync(this);
    }
}
