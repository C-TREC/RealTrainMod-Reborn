package tw.com.c_trec.rtmr.forge.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import tw.com.c_trec.rtmr.forge.compat.projectred.SignalWire;

/** The wires and cables of ProjectRed Transmission that keep a signal, for {@link tw.com.c_trec.rtmr.forge.compat.projectred.ProjectRedWires}. */
@Pseudo
@Mixin(targets = {"mrtjp.projectred.transmission.part.RedwirePart", "mrtjp.projectred.transmission.part.FramedRedwirePart",
        "mrtjp.projectred.transmission.part.BundledCablePart", "mrtjp.projectred.transmission.part.FramedBundledCablePart"}, remap = false)
public abstract class ProjectRedWireMixin implements SignalWire {
    @Shadow(remap = false)
    public abstract void maskChangeEvent(boolean internalChange, boolean externalChange);

    /** ProjectRed computes the signal after its connections were looked at, changed or not */
    @Override
    public void rtmr$recalculate() {
        this.maskChangeEvent(false, false);
    }
}
