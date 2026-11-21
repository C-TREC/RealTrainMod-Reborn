package tw.com.c_trec.rtmr.appleextended.ats;

import jp.ngt.rtm.entity.train.EntityTrainBase;
import net.minecraft.core.BlockPos;

import java.util.function.Function;

/**
 * port: the part of the ARIS mod API (jp.apple.aris, AppleExtended's separate CTC / interlocking mod for 1.12.2, a
 * hard compile dependency there) that the AppleExtended ATS reads: ArisApiUtil.getSection(train),
 * SectionState#resolveNextSignal / #getStartSignal, SignalState#getSignalPositions / #getCurrentAspect / #getSignalId.
 * ARIS has no 1.20 port; a port of it sets {@link #sectionProvider}. Without it every train is outside any section,
 * which is what ARIS answers for a train on a line without ARIS sections (no target, no limit: the ATS never brakes).
 * 1.12 without the ARIS mod installed: NoClassDefFoundError as soon as a train's DataMap enabled the ATS.
 */
public final class ArisBridge {
    /** ArisApiUtil.getSection(train); the same object for the same section (the ATS compares them by identity) */
    public static volatile Function<EntityTrainBase, Section> sectionProvider = train -> null;

    private ArisBridge() {
    }

    public interface Section {
        Signal resolveNextSignal();

        Signal getStartSignal();
    }

    public interface Signal {
        BlockPos[] getSignalPositions();

        int getCurrentAspect();

        String getSignalId();
    }
}
