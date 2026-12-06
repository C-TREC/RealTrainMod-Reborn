/*
 *
 *  * AppleExtended
 *  *
 *  * Original code (c) 2020 anatawa12 and other contributors.
 *  * Modifications (c) 2026 Applepie.
 *  * Modifications (c) 2026 C-TREC (RealTrainMod:Reborn): ported to Minecraft 1.20.1 (Fabric / Forge).
 *  *
 *  * This file is part of AppleExtended, which is a derivative work of fixRTM.
 *  * Both are licensed under the GNU Lesser General Public License version 3.
 *  * See LICENSE.txt in the mod root for full license text.
 *
 *
 */

package jp.ngt.rtm.render;

import jp.ngt.ngtlib.io.ScriptUtil;
import jp.ngt.ngtlib.math.NGTMath;
import jp.ngt.ngtlib.renderer.*;
import tw.com.c_trec.rtmr.ngtlib.renderer.*;
import jp.ngt.ngtlib.renderer.model.Face;
import jp.ngt.ngtlib.renderer.model.GroupObject;
import jp.ngt.ngtlib.util.NGTUtilClient;
import jp.ngt.rtm.modelpack.modelset.ModelSetRail;
import jp.ngt.rtm.rail.RenderMarkerBlock;
import jp.ngt.rtm.rail.TileEntityLargeRailCore;
import jp.ngt.rtm.rail.TileEntityLargeRailSwitchCore;
import jp.ngt.rtm.rail.util.RailMap;
import jp.ngt.rtm.rail.util.RailPosition;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkStatus;
import net.minecraft.world.level.chunk.EmptyLevelChunk;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.Level;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import tw.com.c_trec.rtmr.ngtlib.renderer.compat.GL11;

import java.nio.FloatBuffer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

@Environment(EnvType.CLIENT)
public class RailPartsRendererBase extends TileEntityPartsRenderer<ModelSetRail> {
    protected int currentRailIndex;

    //メモ:これ使うとかえって速度落ちる
    //((Invocable)this.getScript()).getInterface(RailScript.class);

    public RailPartsRendererBase(String... par1) {
        super(par1);
    }

    @Override
    public void init(ModelSetRail par1, ModelObject par2) {
        super.init(par1, par2);
    }

    // KaizPatchX behavior (user decision 2026-11-11): rail static rendering follows K render/RailPartsRenderer.java.
    // - renderRailStatic: the script's renderRailStatic is compiled into a display list (called with -origin as x/y/z)
    //   and the list is replayed at x+origin; it is recompiled only when the static key (geometry, brightness,
    //   caps, model) changes, or while brightness is not yet available.
    // - sampling: max(length*2, minimumSplit) over the whole logical rail, global indices for sectioned rails
    //   (RailRenderGeometryFactory / RailRenderSampling).
    // - errors: script errors are not swallowed (K: "On init script : <name>").
    private static final int BRIGHTNESS_PENDING_RENDER_KEY = Integer.MIN_VALUE;
    private boolean isCompilingStaticRail;
    /** statistics (diagnostic log, dev tests): static rail display lists compiled, the time spent and the longest one */
    public static long STATIC_COMPILES, STATIC_COMPILE_NANOS, STATIC_COMPILE_MAX_NANOS;
    private boolean renderedStaticGeometry;

    /**
     * RenderLargeRailから呼ばれる
     */
    public void renderRail(TileEntityLargeRailCore tileEntity, int index, double par2, double par4, double par6, float par8) {
        try {
            this.currentRailIndex = index;
            long t0 = tw.com.c_trec.rtmr.ngtlib.renderer.compat.RenderProfiler.ON ? System.nanoTime() : 0L;
            this.renderRailStatic(tileEntity, par2, par4, par6, par8);
            long t1 = tw.com.c_trec.rtmr.ngtlib.renderer.compat.RenderProfiler.ON ? System.nanoTime() : 0L;

            this.renderRailDynamic(tileEntity, par2, par4, par6, par8);
            if (tw.com.c_trec.rtmr.ngtlib.renderer.compat.RenderProfiler.ON) {
                tw.com.c_trec.rtmr.ngtlib.renderer.compat.RenderProfiler.SUB[1] += t1 - t0;
                tw.com.c_trec.rtmr.ngtlib.renderer.compat.RenderProfiler.SUB[2] += System.nanoTime() - t1;
                if (this.isSwitchRail(tileEntity)) tw.com.c_trec.rtmr.ngtlib.renderer.compat.RenderProfiler.SUB[4]++;
            }
        } catch (Exception e) {
            throw new RuntimeException("On init script : " + this.modelSet.getConfig().getName(), e);
        }
    }

    /*スクリプト呼び出しメソッド**********************************************************************************/

    /**
     * 形状固定の部分を描画
     */
    protected void renderRailStatic(TileEntityLargeRailCore tileEntity, double x, double y, double z, float par8) {
        if (this.updateStaticDisplayList(tileEntity, x, y, z, par8)) {
            this.renderStaticDisplayList(tileEntity, x, y, z);
        }
    }

    /**
     * port (perf, tw.com.c_trec.rtmr.render.RailListPrewarm): the static display list of rail {@code index} of a core that
     * is not on screen, compiled (or compiled again) exactly as {@link #renderRailStatic} does before it draws it; nothing
     * is drawn. True when the list is up to date afterwards (compiled with the final brightness).
     */
    public boolean prewarmStaticDisplayList(TileEntityLargeRailCore tileEntity, int index, float par8) {
        this.currentRailIndex = index;
        // the brightness of the rail not readable yet (a neighbouring chunk or its light not there): a list compiled now
        // would be compiled again once it is; try later
        if (!this.areRailBrightnessPositionsLoaded(tileEntity)) {
            return false;
        }
        Class<?> c = this.getClass();
        if (c == BasicRailPartsRenderer.class) {
            // its renderRailStatic is renderStaticParts
            this.updateStaticPartsList(tileEntity);
        } else {
            BlockPos pos = tileEntity.getBlockPos();
            this.updateStaticDisplayList(tileEntity, pos.getX(), pos.getY(), pos.getZ(), par8);
        }
        return GLHelper.isValid(tileEntity.glLists[index]) && !tileEntity.shouldRerenderRail
                && tileEntity.getStaticRenderKey(index) != BRIGHTNESS_PENDING_RENDER_KEY;
    }

    /** {@link #prewarmStaticDisplayList} draws nothing and compiles what {@link #renderRailStatic} would: renderers whose renderRailStatic is known */
    public boolean canPrewarmStaticDisplayList() {
        Class<?> c = this.getClass();
        return c == RailPartsRenderer.class || c == BasicRailPartsRenderer.class || c == RailPartsRendererBase.class;
    }

    /** the compile half of {@link #renderRailStatic}: true when there is a list to draw */
    private boolean updateStaticDisplayList(TileEntityLargeRailCore tileEntity, double x, double y, double z, float par8) {
        boolean hasGLList = this.prepareStaticDisplayList(tileEntity);
        boolean brightnessReady = true;
        boolean refreshRequested = tileEntity.shouldRerenderRail
                || tileEntity.getStaticRenderKey(this.currentRailIndex) == BRIGHTNESS_PENDING_RENDER_KEY;
        if (hasGLList && refreshRequested) {
            brightnessReady = this.areRailBrightnessPositionsLoaded(tileEntity);
            if (brightnessReady && !this.shouldRefreshDisplayList(tileEntity)) {
                tileEntity.shouldRerenderRail = false;
                refreshRequested = false;
            }
        }

        if (!hasGLList || (refreshRequested && brightnessReady)) {
            this.compileStaticRailParts(tileEntity, x, y, z, par8);
            hasGLList = GLHelper.isValid(tileEntity.glLists[this.currentRailIndex]);
        }
        return hasGLList;
    }

    /**
     * 形状が変化する部分を描画
     */
    protected void renderRailDynamic(TileEntityLargeRailCore tileEntity, double x, double y, double z, float par8) {
        // port (perf, user decision 2026-11-30): distant rail cores replay the recorded draws of this script on most
        // frames (tw.com.c_trec.rtmr.render.RailScriptThrottle; rtm.cfg Render/distantRailScriptThrottle)
        if (tw.com.c_trec.rtmr.render.RailScriptThrottle.enabled) {
            tw.com.c_trec.rtmr.render.RailScriptThrottle.renderDynamic(this, tileEntity, this.currentRailIndex, x, y, z, par8);
            return;
        }
        this.callScript("renderRailDynamic", null, tileEntity, x, y, z, par8, 0);
    }

    /**
     * port (perf): the script's renderRailDynamic as {@link #renderRailDynamic} calls it (errors reported once, the GL
     * state put back); false when it threw
     */
    public boolean runRailDynamicScript(TileEntityLargeRailCore tileEntity, double x, double y, double z, float par8) {
        this.scriptFailed = false;
        this.callScript("renderRailDynamic", null, tileEntity, x, y, z, par8, 0);
        return !this.scriptFailed;
    }

    /**
     * オブジェクトを描画するかどうか
     *
     * @param objName
     * @param len     セグメント総数
     * @param pos     何番目のセグメントか
     *
     */
    protected boolean shouldRenderObject(TileEntityLargeRailCore tileEntity, String objName, int len, int pos) {
        return (Boolean) this.callScript("shouldRenderObject", Boolean.TRUE, tileEntity, objName, len, pos);
    }

    /*+***************************************************************************************************/

    /**
     * 固定パーツをGLListで描画<br>
     * スクリプトから呼び出し
     */
    public void renderStaticParts(TileEntityLargeRailCore tileEntity, double par2, double par4, double par6) {
        if (this.isCompilingStaticRail) {
            this.renderStaticPartsGeometry(tileEntity);
            return;
        }

        if (this.updateStaticPartsList(tileEntity)) {
            this.renderStaticDisplayList(tileEntity, par2, par4, par6);
        }
    }

    /** the compile half of {@link #renderStaticParts} (not while the script's renderRailStatic is compiled): true when there is a list to draw */
    private boolean updateStaticPartsList(TileEntityLargeRailCore tileEntity) {
        boolean hasGLList = this.prepareStaticDisplayList(tileEntity);
        boolean brightnessReady = true;
        boolean refreshRequested = tileEntity.shouldRerenderRail
                || tileEntity.getStaticRenderKey(this.currentRailIndex) == BRIGHTNESS_PENDING_RENDER_KEY;
        if (hasGLList && refreshRequested) {
            brightnessReady = this.areRailBrightnessPositionsLoaded(tileEntity);
            if (brightnessReady && !this.shouldRefreshDisplayList(tileEntity)) {
                tileEntity.shouldRerenderRail = false;
                refreshRequested = false;
            }
        }

        if (!hasGLList || (refreshRequested && brightnessReady)) {
            long t0 = System.nanoTime();
            GLHelper.startCompile(tileEntity.glLists[this.currentRailIndex]);//GL_COMPILE_AND_EXECUTEは画面がチラつく
            try {
                hasGLList = this.renderStaticPartsGeometry(tileEntity);
            } finally {
                GLHelper.endCompile();
                countStaticCompile(t0);
            }
        }
        return hasGLList;
    }

    private boolean prepareStaticDisplayList(TileEntityLargeRailCore tileEntity) {
        int size = tileEntity.subRails.size() + 1;
        boolean hasGLList = true;
        if (tileEntity.glLists != null && tileEntity.glLists.length != size) {
            for (GLObject list : tileEntity.glLists) {
                GLHelper.deleteGLList(list);
            }
            hasGLList = false;
        }
        tileEntity.ensureRenderCacheCapacity();

        if (hasGLList) {
            hasGLList = GLHelper.isValid(tileEntity.glLists[this.currentRailIndex]);
        }

        if (!hasGLList) {
            tileEntity.glLists[this.currentRailIndex] = GLHelper.generateGLList(tileEntity.glLists[this.currentRailIndex]);
        }

        return hasGLList;
    }

    private void compileStaticRailParts(TileEntityLargeRailCore tileEntity, double x, double y, double z, float par8) {
        long t0 = System.nanoTime();
        GLHelper.startCompile(tileEntity.glLists[this.currentRailIndex]);//GL_COMPILE_AND_EXECUTEは画面がチラつく
        this.isCompilingStaticRail = true;
        this.renderedStaticGeometry = false;
        try {
            double[] origin = this.getRailRenderOrigin(tileEntity);
            // Static display lists are translated again at draw time, so scripts that
            // apply the rail origin manually need the inverse offset while compiling.
            this.callScript("renderRailStatic", null,
                    tileEntity, -origin[0], -origin[1], -origin[2], par8, 0);
            if (!this.renderedStaticGeometry) {
                tileEntity.shouldRerenderRail = false;
            }
        } finally {
            this.renderedStaticGeometry = false;
            this.isCompilingStaticRail = false;
            GLHelper.endCompile();
            countStaticCompile(t0);
        }
    }

    private static void countStaticCompile(long t0) {
        long dt = System.nanoTime() - t0;
        STATIC_COMPILES++;
        STATIC_COMPILE_NANOS += dt;
        if (dt > STATIC_COMPILE_MAX_NANOS) STATIC_COMPILE_MAX_NANOS = dt;
    }

    private boolean renderStaticPartsGeometry(TileEntityLargeRailCore tileEntity) {
        this.renderedStaticGeometry = true;
        RailRenderGeometry geometry = this.createRailGeometry(tileEntity);
        if (!RailRenderGeometryFactory.isRailRenderGeometryValid(
                geometry, tileEntity.getRailRenderMinimumSplit())) {
            tileEntity.shouldRerenderRail = true;
            return false;
        }

        float[][] fa = geometry.getPositions();
        boolean brightnessReady = this.areRailBrightnessPositionsLoaded(tileEntity, fa);
        int[] brightness = this.getRailBrightness(tileEntity, fa);
        List<GroupObject> groups = this.getModelObject().model.getGroupObjects();
        if (groups.isEmpty()) {
            tileEntity.shouldRerenderRail = true;
            return false;
        }
        int renderKey = brightnessReady
                ? this.createStaticRenderKey(tileEntity, geometry, brightness)
                : BRIGHTNESS_PENDING_RENDER_KEY;
        tileEntity.setStaticRenderKey(this.currentRailIndex, renderKey);
        if (fa.length > 0) {
            FloatBuffer fb = this.createMatrix(fa);
            this.tessellateParts(tileEntity, fb, brightness, groups, geometry);
        }
        tileEntity.shouldRerenderRail = !brightnessReady;
        return true;
    }

    private boolean shouldRefreshDisplayList(TileEntityLargeRailCore tileEntity) {
        if (this.getModelObject().model.getGroupObjects().isEmpty()) {
            return true;
        }

        RailRenderGeometry geometry = this.createRailGeometry(tileEntity);
        if (!RailRenderGeometryFactory.isRailRenderGeometryValid(
                geometry, tileEntity.getRailRenderMinimumSplit())) {
            return true;
        }

        float[][] fa = geometry.getPositions();
        int[] brightness = this.getRailBrightness(tileEntity, fa);
        int currentKey = this.createStaticRenderKey(tileEntity, geometry, brightness);
        return currentKey != tileEntity.getStaticRenderKey(this.currentRailIndex);
    }

    private int createStaticRenderKey(TileEntityLargeRailCore tileEntity, RailRenderGeometry geometry, int[] brightness) {
        int key = 31 * Arrays.deepHashCode(geometry.getPositions()) + Arrays.hashCode(brightness);
        key = 31 * key + geometry.getLogicalSampleCount();
        key = 31 * key + Arrays.hashCode(geometry.getLogicalIndices());
        key = 31 * key + (tileEntity.shouldRenderRailStartCap() ? 1 : 0);
        key = 31 * key + (tileEntity.shouldRenderRailEndCap() ? 1 : 0);
        return 31 * key + this.createModelRenderKey();
    }

    private int createModelRenderKey() {
        int key = this.modelSet.getConfig().getName().hashCode();
        key = 31 * key + Arrays.hashCode(this.getAllObjNames());
        key = 31 * key + Arrays.hashCode(
                Arrays.stream(this.getModelObject().textures)
                        .map(texture -> texture == null || texture.material == null || texture.material.texture == null
                                ? ""
                                : texture.material.texture.toString())
                        .toArray(String[]::new)
        );
        return key;
    }

    private void renderStaticDisplayList(TileEntityLargeRailCore tileEntity, double par2, double par4, double par6) {
        double[] origin = this.getRailRenderOrigin(tileEntity);
        GL11.glPushMatrix();
        GL11.glTranslatef((float) (par2 + origin[0]), (float) (par4 + origin[1]), (float) (par6 + origin[2]));
        this.bindTexture(this.getModelObject().textures[0].material.texture);//ディスプレイリストに入れると生成重い
        GLHelper.callList(tileEntity.glLists[this.currentRailIndex]);
        GL11.glPopMatrix();
    }

    public double[] getRailRenderOrigin(TileEntityLargeRailCore tileEntity) {
        RailPosition rp = tileEntity.getRailPositions()[0];
        return getRailRenderOrigin(rp);
    }

    static double[] getRailRenderOrigin(RailPosition rp) {
        return new double[]{
                rp.posX - (double) rp.blockX,
                rp.posY - (double) rp.blockY - 0.0625D,
                rp.posZ - (double) rp.blockZ
        };
    }

    protected double[] getRailWorldRenderOrigin(TileEntityLargeRailCore tileEntity) {
        RailPosition rp = tileEntity.getRailPositions()[0];
        BlockPos pos = tileEntity.getBlockPos();
        return getRailWorldRenderOrigin(rp, pos.getX(), pos.getZ());
    }

    // A switch core may be placed at a different marker from railPositions[0].
    static double[] getRailWorldRenderOrigin(RailPosition rp, int coreX, int coreZ) {
        return new double[]{
                (double) coreX + rp.posX - (double) rp.blockX,
                (double) coreZ + rp.posZ - (double) rp.blockZ
        };
    }

    /**
     * 各レールパーツの位置と向き
     *
     * @return {x, y, z, yaw, pitch, roll}
     */
    protected float[][] createRailPos(TileEntityLargeRailCore par1) {
        double[] origin = this.getRailWorldRenderOrigin(par1);
        RailMap[] rms = par1.getAllRailMaps();
        if (rms != null) {
            List<float[]> list = new ArrayList<>();
            for (RailMap rm : rms) {
                RailRenderGeometry geometry = RailRenderGeometryFactory.createRailRenderGeometry(
                        rm, origin[0], origin[1], par1.getRailRenderMinimumSplit(), par1.getRailRenderEndOffset());
                list.addAll(Arrays.asList(geometry.getPositions()));
            }
            return list.toArray(new float[list.size()][5]);
        }
        return null;
    }

    private RailRenderGeometry createRailGeometry(TileEntityLargeRailCore tileEntity) {
        // port (perf): kept on the core while its inputs are unchanged (RailGeometryCache); only for the renderer
        // classes whose createRailPos is this one
        Class<?> c = this.getClass();
        if (c == RailPartsRenderer.class || c == BasicRailPartsRenderer.class || c == RailPartsRendererBase.class) {
            return tw.com.c_trec.rtmr.render.RailGeometryCache.get(tileEntity, tileEntity.railGeometryCache,
                    h -> tileEntity.railGeometryCache = h, this::buildRailGeometry);
        }
        return this.buildRailGeometry(tileEntity);
    }

    private RailRenderGeometry buildRailGeometry(TileEntityLargeRailCore tileEntity) {
        if (tw.com.c_trec.rtmr.ngtlib.renderer.compat.RenderProfiler.ON) tw.com.c_trec.rtmr.ngtlib.renderer.compat.RenderProfiler.SUB[11]++;
        float[][] positions = this.createRailPos(tileEntity);
        if (positions == null) {
            return null;
        }

        RailMap[] maps = tileEntity.getAllRailMaps();
        if (maps != null && maps.length == 1) {
            RailRenderSamplePlan plan = RailRenderSampling.createRailRenderSamplePlan(
                    maps[0], tileEntity.getRailRenderMinimumSplit());
            if (plan.isSectioned() && plan.getSampleCount() == positions.length) {
                int[] logicalIndices = new int[positions.length];
                for (int i = 0; i < logicalIndices.length; ++i) {
                    logicalIndices[i] = plan.getStartIndex() + i;
                }
                return new RailRenderGeometry(
                        positions, plan.getLogicalSampleCount(), logicalIndices, positions.length == 0);
            }
        }

        int[] logicalIndices = new int[positions.length];
        for (int i = 0; i < logicalIndices.length; ++i) {
            logicalIndices[i] = i;
        }
        return new RailRenderGeometry(positions, positions.length, logicalIndices, false);
    }

    private final FloatBuffer convBuf = FloatBuffer.wrap(new float[]{
            1.0F, 0.0F, 0.0F, 0.0F,
            0.0F, 1.0F, 0.0F, 0.0F,
            0.0F, 0.0F, 1.0F, 0.0F,
            0.0F, 0.0F, 0.0F, 1.0F});

    /**
     * レンダリング用同時変換行列を作製
     */
    protected final FloatBuffer createMatrix(float[][] rp) {
        //rpにNaNが含まれるとダメ
        FloatBuffer buffer = FloatBuffer.allocate(rp.length << 4);
        for (int i = 0; i < rp.length; ++i) {
            FloatBuffer fb = this.convBuf;
            fb = NGTRenderHelper.translate(fb, rp[i][0], rp[i][1], rp[i][2]);
            fb = NGTRenderHelper.rotate(fb, NGTMath.toRadians(rp[i][3]), 'Y');
            fb = NGTRenderHelper.rotate(fb, NGTMath.toRadians(rp[i][4]), 'X');
            fb = NGTRenderHelper.rotate(fb, NGTMath.toRadians(rp[i][5]), 'Z');
            buffer.put(fb);
        }
        return buffer;
    }

    //Entity.getBrightnessForRender()はRenderManager.renderEntityStatic()で呼ばれる

    /**
     * レール上の明るさを一括取得
     */
    protected final int[] getRailBrightness(Level world, int x, int y, int z, float[][] rp) {
        return this.getRailBrightness(world, (double) x, (double) y, (double) z, rp);
    }

    private int[] getRailBrightness(TileEntityLargeRailCore tileEntity, float[][] positions) {
        double[] origin = this.getRailWorldBrightnessOrigin(tileEntity);
        return this.getRailBrightness(
                tileEntity.getWorld(), origin[0], origin[1], origin[2], positions);
    }

    private int[] getRailBrightness(
            Level world, double originX, double originY, double originZ, float[][] positions) {
        final int unavailable = Integer.MIN_VALUE;
        int[] brightness = new int[positions.length];
        int fallback = this.getBrightness(
                world,
                getRailBrightnessCoordinate(originX, 0.0F),
                getRailBrightnessCoordinate(originY, 0.0F),
                getRailBrightnessCoordinate(originZ, 0.0F));
        int previous = unavailable;
        for (int i = 0; i < positions.length; ++i) {
            int x0 = getRailBrightnessCoordinate(originX, positions[i][0]);
            int y0 = getRailBrightnessCoordinate(originY, positions[i][1]);
            int z0 = getRailBrightnessCoordinate(originZ, positions[i][2]);
            if (isRailBrightnessPositionLoaded(world, x0, y0, z0)) {
                brightness[i] = this.getBrightness(world, x0, y0, z0);
                previous = brightness[i];
                fallback = brightness[i];
            } else if (previous != unavailable) {
                brightness[i] = previous;
            } else {
                brightness[i] = unavailable;
            }
        }

        int next = fallback;
        for (int i = brightness.length - 1; i >= 0; --i) {
            if (brightness[i] == unavailable) {
                brightness[i] = next;
            } else {
                next = brightness[i];
            }
        }
        return brightness;
    }

    private boolean areRailBrightnessPositionsLoaded(TileEntityLargeRailCore tileEntity) {
        RailRenderGeometry geometry = this.createRailGeometry(tileEntity);
        return geometry != null && this.areRailBrightnessPositionsLoaded(tileEntity, geometry.getPositions());
    }

    private boolean areRailBrightnessPositionsLoaded(
            TileEntityLargeRailCore tileEntity, float[][] positions) {
        Level world = tileEntity.getWorld();
        double[] origin = this.getRailWorldBrightnessOrigin(tileEntity);
        for (float[] position : positions) {
            int x0 = getRailBrightnessCoordinate(origin[0], position[0]);
            int y0 = getRailBrightnessCoordinate(origin[1], position[1]);
            int z0 = getRailBrightnessCoordinate(origin[2], position[2]);
            if (!isRailBrightnessPositionLoaded(world, x0, y0, z0)) {
                return false;
            }
        }
        return true;
    }

    private double[] getRailWorldBrightnessOrigin(TileEntityLargeRailCore tileEntity) {
        double[] origin = this.getRailRenderOrigin(tileEntity);
        BlockPos pos = tileEntity.getBlockPos();
        return new double[]{
                (double) pos.getX() + origin[0],
                (double) pos.getY() + origin[1],
                (double) pos.getZ() + origin[2]
        };
    }

    static int getRailBrightnessCoordinate(double worldOrigin, float relativePosition) {
        return NGTMath.floor(worldOrigin + (double) relativePosition);
    }

    /**
     * K: y in [0, 256) and the chunk is loaded, not empty and light-populated.
     * 1.20: inside the build height, a real (non-empty) client chunk, and its light data has arrived
     * (LevelLightEngine#lightOnInSection, the 1.20 counterpart of the 1.7.10 isLightPopulated flag).
     */
    private static boolean isRailBrightnessPositionLoaded(Level world, int x, int y, int z) {
        if (world instanceof tw.com.c_trec.rtmr.ngtlib.world.FakeWorldLevel fake) {
            // a rail inside a miniature / NGTO: 1.12 NGTWorld#isBlockLoaded (inside the stored structure)
            return fake.isFakeBlockLoaded(x, y, z);
        }
        if (world.isOutsideBuildHeight(y)) {
            return false;
        }
        ChunkAccess chunk = world.getChunkSource().getChunk(x >> 4, z >> 4, ChunkStatus.FULL, false);
        return isRailBrightnessChunkReady(world, chunk, x, y, z);
    }

    static boolean isRailBrightnessChunkReady(Level world, ChunkAccess chunk, int x, int y, int z) {
        return chunk instanceof LevelChunk && !(chunk instanceof EmptyLevelChunk)
                && world.getLightEngine().lightOnInSection(SectionPos.of(x >> 4, y >> 4, z >> 4));
    }

    /**
     * 指定座標の明るさ取得(バグ回避処理付き)
     */
    public int getBrightness(Level world, int x, int y, int z) {
        int brightness = this.getWorldBrightness(world, x, y, z);
        if (brightness <= 0) {
            brightness = this.getWorldBrightness(world, x, y + 1, z);//一部黒くなる問題回避
        }
        return brightness;
    }

    /**
     * 指定座標の明るさ取得
     */
    private int getWorldBrightness(Level world, int x, int y, int z) {
        // K: isRailBrightnessPositionLoaded ? getLightBrightnessForSkyBlocks(x, y, z, 0) : 0
        return isRailBrightnessPositionLoaded(world, x, y, z)
                ? net.minecraft.client.renderer.LevelRenderer.getLightColor(world, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), new BlockPos(x, y, z))
                : 0;
    }

    /**
     * 引数のパーツを一括描画<br>
     * GLListコンパイル用
     *
     * @param matrix     セグメントごとの座標&角度
     * @param brightness セグメントごとの明るさ
     * @param gObjList   セグメントの構成ObjectのList x セグメント数
     */
    private void tessellateParts(TileEntityLargeRailCore tileEntity, FloatBuffer matrix, int[] brightness,
                                 List<GroupObject> gObjList, RailRenderGeometry geometry) {
        IRenderer tessellator = PolygonRenderer.INSTANCE;
        tessellator.startDrawing(GL11.GL_TRIANGLES);
        int capacity = matrix.capacity() >> 4;
        for (int i = 0; i < capacity; ++i) {
            tessellator.setBrightness(brightness[i]);
            for (GroupObject group : gObjList) {
                if (group.name.startsWith("side")) {
                    boolean isStartCap = i == 0 && tileEntity.shouldRenderRailStartCap();
                    boolean isEndCap = i == capacity - 1 && tileEntity.shouldRenderRailEndCap();
                    if (!isStartCap && !isEndCap) {
                        continue;
                    }
                }//レール全体の端以外は断面を描画しない, +1~2fps

                if (!this.shouldRenderObject(tileEntity, group.name, geometry.getLogicalSampleCount(),
                        geometry.getLogicalIndices()[i])) {
                    continue;
                }//描画するかスクリプト側で判断

                for (int k = 0; k < group.faces.size(); ++k) {
                    Face face = group.faces.get(k);
                    NGTRenderHelper.addFaceWithMatrix(face, tessellator, matrix, i, false);
                }
            }
        }
        tessellator.draw();
    }

    public String[] getAllObjNames() {
        List<GroupObject> gObj = this.modelObj.model.getGroupObjects();
        String[] aStr = new String[gObj.size()];
        for (int i = 0; i < aStr.length; ++i) {
            aStr[i] = gObj.get(i).name;
        }
        return aStr;
    }

    public boolean isSwitchRail(TileEntityLargeRailCore tileEntity) {
        return tileEntity.getAllRailMaps().length > 1;
    }

    public void renderRailMapStatic(TileEntityLargeRailSwitchCore tileEntity, RailMap rm, int max, int startIndex, int endIndex, Parts... pArray) {
        double[] origPos = rm.getRailPos(max, 0);
        double origHeight = rm.getRailHeight(max, 0);
        // KaizPatchX behavior (user decision 2026-11-11): relative to K's world render origin (switch core may sit
        // at a different marker than railPositions[0])
        double[] origin = this.getRailWorldRenderOrigin(tileEntity);
        //レール全体の始点からの移動差分
        float moveX = (float) (origPos[1] - origin[0]);
        float moveZ = (float) (origPos[0] - origin[1]);

        //頂点-中間点
        for (int i = startIndex; i <= endIndex; ++i) {
            double[] p1 = rm.getRailPos(max, i);
            double h = rm.getRailHeight(max, i);
            float x0 = moveX + (float) (p1[1] - origPos[1]);
            float y0 = (float) (h - origHeight);
            float z0 = moveZ + (float) (p1[0] - origPos[0]);
            float yaw = rm.getRailRotation(max, i);
            float pitch = rm.getRailPitch(max, i);

            this.setBrightness(this.getBrightness(tileEntity.getWorld(),
                    NGTMath.floor(origPos[1] + x0), tileEntity.getPos().getY(), NGTMath.floor(origPos[0] + z0)));
            GL11.glPushMatrix();
            GL11.glTranslatef(x0, y0, z0);
            GL11.glRotatef(yaw, 0.0F, 1.0F, 0.0F);
            GL11.glRotatef(-pitch, 1.0F, 0.0F, 0.0F);
            for (int j = 0; j < pArray.length; ++j) {
                pArray[j].render(this);
            }
            GL11.glPopMatrix();
        }
    }

    public ModelObject getModelObject() {
        return this.modelSet.modelObj;
    }

    public void setBrightness(int par1) {
        GLHelper.setBrightness(par1);
    }

    //debug//////////////////////////////////////////////////////

    protected void renderRailPosArray(RailPosition[] rps, RailMap[] rms) {
        GL11.glDisable(GL11.GL_TEXTURE_2D);
        GLHelper.disableLighting();
        float lineWidth = (float) NGTUtilClient.getMinecraft().getWindow().getHeight() * 0.005F;
        float prevLineWidth = GL11.glGetFloat(GL11.GL_LINE_WIDTH);
        GL11.glLineWidth(lineWidth);

        double sx = rps[0].posX;
        double sy = rps[0].posY;
        double sz = rps[0].posZ;

        for (RailPosition rp : rps) {
            this.renderRailPos(rp, sx, sy, sz);
        }

        for (RailMap rm : rms) {
            this.renderRailMap(rm, sx, sy, sz);
        }

        GL11.glLineWidth(prevLineWidth);
        GLHelper.enableLighting();
        GL11.glEnable(GL11.GL_TEXTURE_2D);
    }

    private void renderRailPos(RailPosition rp, double sx, double sy, double sz) {
        float lineLen = 2.0F;

        GL11.glPushMatrix();
        GL11.glTranslatef((float) (rp.posX - sx), (float) (rp.posY - sy), (float) (rp.posZ - sz));

        RenderMarkerBlock.renderLine(0.0F, 0.0F, 0.0F, 0.0F, lineLen, 0.0F, 0xFF0000);

        GL11.glPushMatrix();
        GL11.glRotatef(rp.anchorYaw, 0.0F, 1.0F, 0.0F);
        RenderMarkerBlock.renderLine(0.0F, 0.0F, 0.0F, 0.0F, 0.0F, rp.anchorLengthHorizontal, 0xFF0000);

        GL11.glPushMatrix();
        GL11.glRotatef(-rp.anchorPitch, 1.0F, 0.0F, 0.0F);
        RenderMarkerBlock.renderLine(0.0F, 0.0F, 0.0F, 0.0F, 0.0F, rp.anchorLengthVertical, 0xFF0000);
        GL11.glPopMatrix();

        GL11.glPushMatrix();
        GL11.glRotatef(rp.cantEdge, 0.0F, 0.0F, 1.0F);
        RenderMarkerBlock.renderLine(0.0F, 0.0F, 0.0F, lineLen, 0.0F, 0.0F, 0xFF0000);
        RenderMarkerBlock.renderLine(0.0F, 0.0F, 0.0F, -lineLen, 0.0F, 0.0F, 0xFF0000);
        GL11.glPopMatrix();

        GL11.glPopMatrix();

        GL11.glPopMatrix();
    }

    private void renderRailMap(RailMap rm, double sx, double sy, double sz) {
        GL11.glPushMatrix();
        GL11.glTranslatef((float) (rm.getStartRP().posX - sx), (float) (rm.getStartRP().posY - sy), (float) (rm.getStartRP().posZ - sz));
        int split = (int) (rm.getLength() * 2.0D);
        double[] stPoint = rm.getRailPos(split, 0);
        double startH = rm.getStartRP().posY;
        float moveX = (float) (stPoint[1] - sx);
        float moveZ = (float) (stPoint[0] - sz);
        for (int i = 0; i <= split; ++i) {
            double[] curPoint = rm.getRailPos(split, i);
            float x = moveX + (float) (curPoint[1] - stPoint[1]);
            float y = (float) (rm.getRailHeight(split, i) - startH);
            float z = moveZ + (float) (curPoint[0] - stPoint[0]);
            RenderMarkerBlock.renderLine(x, y, z, x, y + 1.5F, z, 0x00FF00);
        }
        GL11.glPopMatrix();
    }
}
