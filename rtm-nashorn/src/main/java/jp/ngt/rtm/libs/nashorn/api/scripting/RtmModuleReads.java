package jp.ngt.rtm.libs.nashorn.api.scripting;

/**
 * RTM addition to the relocated Nashorn: lets the Nashorn module read another module. On Forge this jar is a named
 * module of the game layer, and the code RTM's mixin puts into Nashorn's Context (legacy class names of pack scripts)
 * uses classes of the Mixin and RTM modules; a module can only add reads for itself, hence this class inside it.
 * No effect where Nashorn is on the class path (Fabric: unnamed module, reads everything).
 */
public final class RtmModuleReads {
    private RtmModuleReads() {
    }

    public static void addReads(Module other) {
        RtmModuleReads.class.getModule().addReads(other);
    }
}
