package jp.ngt.rtm.rail.ext;

/**
 * port addition: marker of a stand-in {@link jp.ngt.rtm.rail.TileEntityLargeRailCore} for a rail of another mod
 * (see {@link ExternalRailProvider}). Such a core is not a block in the world: RTM code that works on RTM rail blocks
 * only (e.g. the AppleExtended free endpoint resolver) skips it.
 */
public interface ExternalRailCore {
}
