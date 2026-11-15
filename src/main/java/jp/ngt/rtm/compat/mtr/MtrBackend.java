package jp.ngt.rtm.compat.mtr;

import net.minecraft.server.MinecraftServer;

import java.util.Collection;
import java.util.List;

/**
 * port addition (MTR rail compat): the part that touches MTR classes, implemented in
 * {@code jp.ngt.rtm.compat.mtr.impl} (loaded by name only when MTR is installed, see {@link MtrRailCompat#init()}).
 * Everything here must be safe to call at any time; errors are reported to {@link MtrRailCompat#disable}.
 */
public interface MtrBackend {
    /** called at the end of MTR {@code Data#sync} (MTR's simulation thread or the server thread) */
    void onDataSync(Object data);

    /** server thread, every few seconds: find MTR's simulators and ask them for a snapshot when theirs changed */
    void poll(MinecraftServer server);

    /** server thread: MTR signal block occupancy for the given rails (MTR {@code Rail#blockRail}, run on MTR's thread) */
    void blockRails(String dimension, Collection<String> railIds);

    /** server stopped: forget MTR's simulators */
    void serverStopped();

    /** debug lines for /rtm mtr probe: MTR side state of these rails (signal colours, blocked colours) */
    List<String> describeRails(String dimension, Collection<String> railIds);
}
