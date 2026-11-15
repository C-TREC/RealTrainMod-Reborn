package jp.ngt.rtm.rail.ext;

import jp.ngt.rtm.entity.train.EntityBogie;
import jp.ngt.rtm.rail.TileEntityLargeRailBase;
import jp.ngt.rtm.rail.TileEntityLargeRailCore;
import jp.ngt.rtm.rail.util.RailMap;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;

/**
 * port addition: rails of another mod that RTM trains and installed objects can use. Such rails have no RTM rail
 * blocks; the provider answers with stand-in rail cores (which implement {@link ExternalRailCore}) and their rail maps.
 * Registered with {@link ExternalRails#register} by an add-on mod (entrypoint {@value ExternalRails#ENTRYPOINT}).
 * <p>
 * Every hook is a fallback after the RTM lookup found nothing (or, for a bogie already on an external rail, before
 * it). Without a provider RTM takes its own path unchanged. Each method must be cheap to call when the provider is
 * inactive (option off, error): it then returns its "nothing here" value ({@code false}, {@code null}, or the RTM
 * result passed in). All methods are called on the logical side that RTM calls them on; providers decide themselves
 * whether to answer on the client.
 */
public interface ExternalRailProvider {
    /** the RTM rail lookup of EntityBogie#getRail (AE free endpoint resolver + getRtmRailFromCoordinates) */
    @FunctionalInterface
    interface RtmRailLookup {
        TileEntityLargeRailCore find(double px, double py, double pz);
    }

    /**
     * EntityBogie#getRail, first: true when the bogie's current rail is one of this provider's and the provider is
     * active; {@link #getRailForBogie} then decides the rail.
     */
    boolean handlesBogieRail(TileEntityLargeRailCore current);

    /** EntityBogie#getRail for a bogie on an external rail ({@link #handlesBogieRail} was true) */
    TileEntityLargeRailCore getRailForBogie(EntityBogie bogie, double px, double py, double pz, RtmRailLookup rtm);

    /**
     * EntityBogie#getRail after the RTM lookup found {@code rtm} (non-null): the rail to use, normally {@code rtm}
     * (an external rail joined at the end of the RTM rail otherwise)
     */
    TileEntityLargeRailCore afterRtmRail(EntityBogie bogie, TileEntityLargeRailCore rtm, double px, double py, double pz);

    /** EntityBogie#getRail when the RTM lookup found nothing: an external rail, or null */
    TileEntityLargeRailCore findRailForBogie(EntityBogie bogie, double px, double py, double pz);

    /** TileEntityLargeRailBase#getRailFromCoordinates when no RTM rail block was found: an external rail, or null */
    TileEntityLargeRailBase getRailAt(Level level, double px, double py, double pz, int minY);

    /** TileEntityLargeRailBase#getRailMapFromCoordinates when no RTM rail block was found: an external rail map, or null */
    RailMap getRailMapAt(Level level, Entity entity, double px, double py, double pz);

    /** train item / installed objects: the clicked block (x, y, z) had no RTM rail; an external rail map there, or null */
    RailMap getRailMapForPlacement(Level level, Entity entity, int x, int y, int z);

    /** EntityATC with no RTM rail below: set the signal of the external rails through it; false when there is none */
    boolean setSignalAt(Level level, double x, double y, double z, int signal);

    /**
     * EntityTrainDetector with no RTM rail below: whether an RTM train is on an external rail through it; null when
     * there is no external rail
     */
    Boolean isOccupiedAt(Level level, double x, double y, double z);
}
