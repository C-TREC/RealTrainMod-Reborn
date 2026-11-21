package tw.com.c_trec.rtmr.ngtlib.renderer.compat;

import jp.ngt.ngtlib.block.TileEntityCustom;
import jp.ngt.ngtlib.io.NGTLog;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import tw.com.c_trec.rtmr.platform.client.WorldRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.AABB;
import jp.ngt.ngtlib.renderer.model.Face;
import jp.ngt.ngtlib.renderer.model.GroupObject;
import jp.ngt.ngtlib.renderer.model.IModelNGT;
import jp.ngt.ngtlib.renderer.model.PolygonModel;
import jp.ngt.ngtlib.renderer.model.Vertex;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.Collections;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * Frustum culling of legacy (1.12 TESR) block entity renderers by their render bounding box.
 * <p>
 * 1.12 (Forge RenderGlobal#renderEntities) drew a TESR when
 * <ol>
 * <li>its render chunk was in {@code renderInfos} (visible: frustum + cave culling), or its renderer was a global
 * renderer ({@code isGlobalRenderer}), and</li>
 * <li>{@code TileEntity#getRenderBoundingBox} intersected the camera frustum (INFINITE box = always), and</li>
 * <li>the camera was closer than {@code getMaxRenderDistanceSquared} to the block centre.</li>
 * </ol>
 * 1.20.4 has (1) (section visibility / {@code shouldRenderOffScreen}) and a distance check, but no per block entity
 * frustum test. This class adds (2) and, in {@link Mode#EXTENDED} (default), fixes the 1.12 defect that (1) hides a
 * model whose own section is off screen while its body is on screen: a block entity whose culling box reaches outside
 * its own 16^3 section goes to the global list (drawn whatever its section's visibility) and is drawn only when that
 * box intersects the frustum (as 1.7.10 did for every TESR). See {@link TileEntitySpecialRenderer#getCullingBox}.
 * <p>
 * {@link Mode#LEGACY_112} ({@code -Drtm.cullmode=1.12}): exactly the 1.12 rule (1.12 boxes, only 1.12 global renderers
 * bypass section visibility).
 * <p>
 * 1.20.4 adds a global block entity to both the section list and the global list (drawn twice when the section is
 * visible); 1.12 put it only in the global set. The per-frame mark below draws it once, as 1.12 did.
 */
@Environment(EnvType.CLIENT)
public final class BlockEntityCulling {
    public enum Mode {LEGACY_112, EXTENDED}

    public static Mode mode = "1.12".equals(System.getProperty("rtm.cullmode")) ? Mode.LEGACY_112 : Mode.EXTENDED;

    /** game ticks a cached culling box is kept before it is recomputed (load() also drops it) */
    private static final int BOX_REFRESH_TICKS = 20;

    private static Frustum frustum;
    private static int frame;
    /** counters of the frame being rendered / the last finished frame (tests, F3-free diagnostics) */
    private static int tested, culled, lastTested, lastCulled;
    private static boolean errorLogged;

    private BlockEntityCulling() {
    }

    public static void init() {
        WorldRenderEvents.AFTER_SETUP.register(ctx -> {
            frustum = ctx.frustum();
            ++frame;
            lastTested = tested;
            lastCulled = culled;
            tested = 0;
            culled = 0;
        });
        // block entity renderers called outside the level pass (item / GUI previews) are never culled
        WorldRenderEvents.END.register(ctx -> frustum = null);
    }

    /** frames rendered so far (a block entity whose legacyCullFrame equals it was tested this frame) */
    public static int frame() {
        return frame;
    }

    public static int getLastTested() {
        return lastTested;
    }

    /** block entities whose box was outside the frustum in the last frame (not drawn) */
    public static int getLastCulled() {
        return lastCulled;
    }

    /** {@code shouldRenderOffScreen} (evaluated when the section is compiled, on a section compile thread) */
    static <T extends BlockEntity> boolean shouldRenderOffScreen(TileEntitySpecialRenderer<T> renderer, T te) {
        if (renderer.isGlobalRenderer(te)) {
            return true;
        }
        if (mode == Mode.LEGACY_112 || !(te instanceof TileEntityCustom)) {
            return false;
        }
        TileEntityCustom tile = (TileEntityCustom) te;
        AABB box = tile.legacyCullBox;
        if (box == null) {
            box = computeBox(renderer, te); // not cached here (compile thread)
        }
        boolean outside = isOutsideSection(te.getBlockPos(), box);
        tile.legacyCullOffScreen = outside;
        return outside;
    }

    /** the frustum part of {@code shouldRender} (render thread); true = draw */
    static <T extends BlockEntity> boolean isVisible(TileEntitySpecialRenderer<T> renderer, T te) {
        if (!(te instanceof TileEntityCustom)) {
            return true;
        }
        TileEntityCustom tile = (TileEntityCustom) te;
        if (IrisCompat.isShadowPass()) {
            // Iris shadow pass: the camera frustum does not apply (Iris culls the shadow sections itself), a block entity
            // off screen still casts its shadow into view; only the global-list duplicate is skipped, with its own mark
            // so that the main pass of the frame still draws it
            if (tile.legacyCullShadowFrame == frame) return false;
            tile.legacyCullShadowFrame = frame;
            return true;
        }
        Frustum f = frustum;
        if (f == null) {
            return true;
        }
        if (tile.legacyCullFrame == frame) {
            return false; // already tested this frame (global block entity in a visible section)
        }
        tile.legacyCullFrame = frame;
        AABB box = getBox(renderer, tile, te);
        ++tested;
        if (box != TileEntityCustom.INFINITE_EXTENT_AABB && !f.isVisible(box)) {
            ++culled;
            return false;
        }
        return true;
    }

    private static <T extends BlockEntity> AABB getBox(TileEntitySpecialRenderer<T> renderer, TileEntityCustom tile, T te) {
        AABB box = tile.legacyCullBox;
        Level level = te.getLevel();
        long time = level != null ? level.getGameTime() : 0L;
        if (box == null || time - tile.legacyCullBoxTime >= BOX_REFRESH_TICKS || time < tile.legacyCullBoxTime) {
            box = computeBox(renderer, te);
            tile.legacyCullBox = box;
            tile.legacyCullBoxTime = time;
            if (mode == Mode.EXTENDED && !renderer.isGlobalRenderer(te)
                    && isOutsideSection(te.getBlockPos(), box) != tile.legacyCullOffScreen) {
                // the box crossed its section boundary since the section was compiled: recompile so that
                // shouldRenderOffScreen is evaluated again
                BlockPos pos = te.getBlockPos();
                tile.legacyCullOffScreen = !tile.legacyCullOffScreen;
                Minecraft.getInstance().levelRenderer.setSectionDirty(
                        SectionPos.blockToSectionCoord(pos.getX()), SectionPos.blockToSectionCoord(pos.getY()),
                        SectionPos.blockToSectionCoord(pos.getZ()));
            }
        }
        return box;
    }

    private static <T extends BlockEntity> AABB computeBox(TileEntitySpecialRenderer<T> renderer, T te) {
        try {
            AABB box = mode == Mode.LEGACY_112 ? renderer.getLegacyRenderBoundingBox(te) : renderer.getCullingBox(te);
            if (box == null || Double.isNaN(box.minX) || Double.isNaN(box.minY) || Double.isNaN(box.minZ)
                    || Double.isNaN(box.maxX) || Double.isNaN(box.maxY) || Double.isNaN(box.maxZ)
                    || Double.isInfinite(box.minX) || Double.isInfinite(box.maxX)
                    || Double.isInfinite(box.minY) || Double.isInfinite(box.maxY)
                    || Double.isInfinite(box.minZ) || Double.isInfinite(box.maxZ)) {
                return TileEntityCustom.INFINITE_EXTENT_AABB;
            }
            return box;
        } catch (RuntimeException e) {
            if (!errorLogged) {
                errorLogged = true;
                NGTLog.debug("[BlockEntityCulling] culling box of %s failed (drawn without culling): %s", te, e);
            }
            return TileEntityCustom.INFINITE_EXTENT_AABB;
        }
    }

    /** geometry bounds per model (incl. MQO mirrored faces, which IModelNGT#getSize leaves out) */
    private static final Map<IModelNGT, float[]> MODEL_BOUNDS = Collections.synchronizedMap(new WeakHashMap<>());

    /**
     * Bounds [minX, minY, minZ, maxX, maxY, maxZ] of a model's geometry in its own space (polygon models: every face
     * vertex; others: {@link IModelNGT#getSize}), or null.
     */
    public static float[] getModelBounds(IModelNGT model) {
        if (model == null) {
            return null;
        }
        return MODEL_BOUNDS.computeIfAbsent(model, m -> {
            float[] b = null;
            if (m instanceof PolygonModel) {
                for (GroupObject g : m.getGroupObjects()) {
                    // every face vertex in order (the former loop, moved to GroupObject: packed models answer it from
                    // their arrays without creating Face objects)
                    b = g.accumulateVertexBounds(b);
                }
            }
            if (b == null) {
                float[] s = m.getSize();
                b = s == null || s.length < 6 ? null : s.clone();
            }
            return b;
        });
    }

    /** union into {@code dst} (6 floats) of {@code src} translated by (tx, ty, tz); dst null = copy */
    public static float[] union(float[] dst, float[] src, float tx, float ty, float tz) {
        if (src == null) {
            return dst;
        }
        if (dst == null) {
            return new float[]{src[0] + tx, src[1] + ty, src[2] + tz, src[3] + tx, src[4] + ty, src[5] + tz};
        }
        dst[0] = Math.min(dst[0], src[0] + tx);
        dst[1] = Math.min(dst[1], src[1] + ty);
        dst[2] = Math.min(dst[2], src[2] + tz);
        dst[3] = Math.max(dst[3], src[3] + tx);
        dst[4] = Math.max(dst[4], src[4] + ty);
        dst[5] = Math.max(dst[5], src[5] + tz);
        return dst;
    }

    /** world box around the 8 corners of the local box {@code b} transformed by {@code m}, then moved by (ox, oy, oz) */
    public static AABB transform(Matrix4f m, float[] b, double ox, double oy, double oz) {
        Vector3f v = new Vector3f();
        float x0 = Float.POSITIVE_INFINITY, y0 = Float.POSITIVE_INFINITY, z0 = Float.POSITIVE_INFINITY;
        float x1 = Float.NEGATIVE_INFINITY, y1 = Float.NEGATIVE_INFINITY, z1 = Float.NEGATIVE_INFINITY;
        for (int i = 0; i < 8; ++i) {
            m.transformPosition(b[(i & 1) == 0 ? 0 : 3], b[(i & 2) == 0 ? 1 : 4], b[(i & 4) == 0 ? 2 : 5], v);
            x0 = Math.min(x0, v.x);
            y0 = Math.min(y0, v.y);
            z0 = Math.min(z0, v.z);
            x1 = Math.max(x1, v.x);
            y1 = Math.max(y1, v.y);
            z1 = Math.max(z1, v.z);
        }
        return new AABB(ox + x0, oy + y0, oz + z0, ox + x1, oy + y1, oz + z1);
    }

    /** {@code a} ∪ {@code b} (INFINITE stays INFINITE) */
    public static AABB union(AABB a, AABB b) {
        if (a == TileEntityCustom.INFINITE_EXTENT_AABB || b == TileEntityCustom.INFINITE_EXTENT_AABB) {
            return TileEntityCustom.INFINITE_EXTENT_AABB;
        }
        return a.minmax(b);
    }

    private static boolean isOutsideSection(BlockPos pos, AABB box) {
        if (box == TileEntityCustom.INFINITE_EXTENT_AABB) {
            return false; // 1.12: an INFINITE box draws whenever the section is visible
        }
        int sx = pos.getX() & ~15, sy = pos.getY() & ~15, sz = pos.getZ() & ~15;
        return box.minX < sx || box.minY < sy || box.minZ < sz
                || box.maxX > sx + 16 || box.maxY > sy + 16 || box.maxZ > sz + 16;
    }
}
