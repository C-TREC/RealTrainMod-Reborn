package tw.com.c_trec.rtmr.compat.script;

import jdk.dynalink.linker.GuardingDynamicLinker;
import jdk.dynalink.linker.GuardingDynamicLinkerExporter;

import java.util.List;

/** Picked up by Nashorn's dynalink factory through META-INF/services. */
public final class LegacyLinkerExporter extends GuardingDynamicLinkerExporter {
    @Override
    public List<GuardingDynamicLinker> get() {
        LegacyMappings.init();
        return List.of(new LegacyMemberLinker());
    }
}
