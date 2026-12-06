package tw.com.c_trec.rtmr.render;

import jp.ngt.ngtlib.math.Vec3;
import jp.ngt.rtm.electric.Connection;
import jp.ngt.rtm.electric.Connection.ConnectionType;
import jp.ngt.rtm.electric.RenderElectricalWiring;
import jp.ngt.rtm.electric.TileEntityConnectorBase;
import jp.ngt.rtm.modelpack.state.ResourceState;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import tw.com.c_trec.rtmr.render.retained.RetainedCache;
import tw.com.c_trec.rtmr.render.retained.RetainedKind;

/**
 * port (perf, user decision 2026-12-05): insulators / connectors (their model and the wires they are the root of, one
 * RenderElectricalWiring#renderElectricalWiring call per render pass) drawn from records ({@link RetainedCache}) and
 * merged per 16 x 16 block column (rtm.cfg Render/replayUnchangedModels, Render/replayRegionMerge). The signature: the
 * connector's model, colour and placement, its wire position, every connection - type, end, model, colour - and the
 * position of each wire end, the other connector's wire position included. A wire held by a player (it follows the hand
 * every frame) is never recorded.
 */
@Environment(EnvType.CLIENT)
public final class WiringRenderCache implements RetainedKind<TileEntityConnectorBase> {
    public static final RetainedCache<TileEntityConnectorBase> CACHE = new RetainedCache<>(new WiringRenderCache(),
            Integer.getInteger("rtm.perf.wirereplay.recheck", 1000), Integer.getInteger("rtm.perf.wirereplay.maxrecheck", 8000),
            Integer.getInteger("rtm.perf.wireregion.size", 16), 0);

    private WiringRenderCache() {
    }

    /** draws {@code te} at {@code x, y, z} (block - camera) for render pass {@code pass}; {@code body} draws it as before */
    public static void render(TileEntityConnectorBase te, int pass, double x, double y, double z, float partialTicks, Runnable body) {
        CACHE.render(te, pass, x, y, z, partialTicks, body);
    }

    /** statistics since {@link #resetStats}, per frame */
    public static String stats(double frames) {
        return CACHE.stats(frames);
    }

    public static void resetStats() {
        CACHE.resetStats();
    }

    @Override
    public String name() {
        return "wire";
    }

    @Override
    public RetainedCache.Holder holder(TileEntityConnectorBase te) {
        return te.wiringRenderCache instanceof RetainedCache.Holder h ? h : null;
    }

    @Override
    public void holder(TileEntityConnectorBase te, RetainedCache.Holder h) {
        te.wiringRenderCache = h;
    }

    /** what the drawing reads, hashed; 0 = not recordable (a wire to a player) */
    @Override
    public long signature(TileEntityConnectorBase te, float partialTicks) {
        ResourceState<?> st = te.getResourceState();
        long h = System.identityHashCode(st.getResourceSet());
        h = h * 31 + System.identityHashCode(st.getDataMap());
        h = h * 31 + st.getDataMap().version;
        h = h * 31 + st.color;
        h = h * 31 + Float.floatToRawIntBits(te.getOffsetX());
        h = h * 31 + Float.floatToRawIntBits(te.getOffsetY());
        h = h * 31 + Float.floatToRawIntBits(te.getOffsetZ());
        h = h * 31 + Float.floatToRawIntBits(te.getScale());
        h = h * 31 + Float.floatToRawIntBits(te.getRotation());
        h = h * 31 + Float.floatToRawIntBits(te.getRotationX());
        h = h * 31 + Float.floatToRawIntBits(te.getRotationZ());
        h = h * 31 + te.getBlockMetadata();
        Vec3 wp = te.getWirePos();
        if (wp != null) {
            h = h * 31 + Double.hashCode(wp.getX());
            h = h * 31 + Double.hashCode(wp.getY());
            h = h * 31 + Double.hashCode(wp.getZ());
            for (Connection c : te.getConnnectionList()) {
                if (c.type == ConnectionType.TO_PLAYER && c.type.isVisible && c.isRoot) return 0L;
                h = h * 31 + c.type.ordinal();
                h = h * 31 + (c.isRoot ? 1 : 0);
                h = h * 31 + c.x;
                h = h * 31 + c.y;
                h = h * 31 + c.z;
                ResourceState<?> cs = c.getResourceState();
                h = h * 31 + System.identityHashCode(cs.getResourceSet());
                h = h * 31 + cs.color;
                if (c.type.isVisible && c.isRoot) {
                    Vec3 t = RenderElectricalWiring.INSTANCE.getConnectedTarget(te, c, partialTicks);
                    h = h * 31 + Double.hashCode(t.getX());
                    h = h * 31 + Double.hashCode(t.getY());
                    h = h * 31 + Double.hashCode(t.getZ());
                }
            }
        }
        return h == 0L ? 1L : h;
    }
}
