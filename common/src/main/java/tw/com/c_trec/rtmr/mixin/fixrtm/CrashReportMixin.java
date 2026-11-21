package tw.com.c_trec.rtmr.mixin.fixrtm;

import com.anatawa12.fixRtm.FixRtm;
import tw.com.c_trec.rtmr.fixrtm.utils.ICrashCallable;
import net.minecraft.CrashReport;
import net.minecraft.SystemReport;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * port: Forge 1.12 FMLCommonHandler#registerCrashCallable (fixRTM FixRtm.construct registers "RTM Model Status").
 * Forge called every crash callable when the report text was built and listed it under "System Details"; this does
 * the same when {@link CrashReport#getDetails(StringBuilder)} writes the details (System Details at its end).
 */
@Mixin(CrashReport.class)
public abstract class CrashReportMixin {
    @Shadow
    @Final
    private SystemReport systemReport;

    @Inject(method = "getDetails(Ljava/lang/StringBuilder;)V", at = @At("HEAD"))
    private void rtm$fixRtmCrashCallable(StringBuilder builder, CallbackInfo ci) {
        ICrashCallable callable = FixRtm.INSTANCE.getCrashCallable();
        if (callable != null) {
            this.systemReport.setDetail(callable.getLabel(), () -> {
                try {
                    return callable.call();
                } catch (Exception e) {
                    throw new RuntimeException(e); // SystemReport#setDetail logs it and writes "ERR" (Forge: "~~ERROR~~")
                }
            });
        }
    }
}
