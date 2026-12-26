package tw.com.c_trec.rtmr.compat.dh;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexSorting;
import jp.ngt.ngtlib.renderer.GLHelper;
import jp.ngt.rtm.RTMCore;
import jp.ngt.rtm.rail.RenderLargeRail;
import jp.ngt.rtm.rail.TileEntityLargeRailCore;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import org.joml.Matrix4f;
import tw.com.c_trec.rtmr.ngtlib.renderer.compat.GL11;
import tw.com.c_trec.rtmr.ngtlib.renderer.compat.IrisCompat;
import tw.com.c_trec.rtmr.ngtlib.renderer.compat.LegacyGL;
import tw.com.c_trec.rtmr.ngtlib.renderer.compat.MinecraftForgeClient;
import tw.com.c_trec.rtmr.rail.RoadbedSnow;

import java.util.ArrayDeque;

/**
 * The colour of each rail block as seen from above, for the far view: the rail (its ballast, sleepers and rails, as its
 * pack draws it) is drawn once, from straight above, in full light, into an off-screen target of {@link #PX} pixels per
 * block; each block's colour is the mean of its drawn pixels. One rail per frame at most, after the level is drawn.
 * Not while a shader pack is in use (its programs draw into its own buffers): those rails keep their ballast colour.
 */
@Environment(EnvType.CLIENT)
public final class RailTopColors {
    /** pixels per block side */
    private static final int PX = 4;
    /** the largest target side (pixels); longer rails are drawn in tiles */
    private static final int MAX_SIDE = 1024;
    private static final ArrayDeque<Job> QUEUE = new ArrayDeque<>();
    private static RenderTarget target;
    private static DynamicTexture white;
    private static boolean errorLogged;
    /** rails coloured so far: FarModels writes the far view cache again when this grows */
    static int captured;

    record Job(TileEntityLargeRailCore core, long[] blocks) {
    }

    private RailTopColors() {
    }

    static void queue(TileEntityLargeRailCore core, long[] blocks) {
        QUEUE.add(new Job(core, blocks));
    }

    /** end of the level pass: colours one queued rail */
    public static void frame() {
        if (QUEUE.isEmpty() || !DistantHorizonsCompat.active()) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            QUEUE.clear();
            return;
        }
        if (IrisCompat.loaded() && IrisCompat.isShaderPackInUse()) return; // kept for later
        Job job = QUEUE.poll();
        if (job.core.isRemoved() || job.core.getLevel() != mc.level || job.blocks.length == 0) return;
        try {
            capture(job);
            captured++;
        } catch (Throwable e) {
            // draws the rail with its pack's model and scripts, which never crash the game
            if (!errorLogged) {
                errorLogged = true;
                RTMCore.LOGGER.warn("[RTM] far view: the colours of a rail could not be taken (reported once)", e);
            }
        } finally {
            mc.getMainRenderTarget().bindWrite(true);
        }
    }

    private static void capture(Job job) {
        int minX = Integer.MAX_VALUE, minZ = Integer.MAX_VALUE, maxX = Integer.MIN_VALUE, maxZ = Integer.MIN_VALUE, maxY = Integer.MIN_VALUE;
        for (long p : job.blocks) {
            int x = net.minecraft.core.BlockPos.getX(p), y = net.minecraft.core.BlockPos.getY(p), z = net.minecraft.core.BlockPos.getZ(p);
            minX = Math.min(minX, x);
            maxX = Math.max(maxX, x);
            minZ = Math.min(minZ, z);
            maxZ = Math.max(maxZ, z);
            maxY = Math.max(maxY, y);
        }
        int tile = MAX_SIDE / PX;
        java.util.Map<Long, int[]> acc = new java.util.HashMap<>();
        for (int tx = minX; tx <= maxX; tx += tile) {
            for (int tz = minZ; tz <= maxZ; tz += tile) {
                int w = Math.min(tile, maxX - tx + 1), h = Math.min(tile, maxZ - tz + 1);
                if (!anyIn(job.blocks, tx, tz, w, h)) continue;
                NativeImage img = draw(job.core, tx, tz, w, h, maxY + 8);
                try {
                    for (int bz = 0; bz < h; ++bz) {
                        for (int bx = 0; bx < w; ++bx) {
                            int n = 0, r = 0, g = 0, b = 0;
                            for (int py = 0; py < PX; ++py) {
                                for (int px = 0; px < PX; ++px) {
                                    int c = img.getPixelRGBA(bx * PX + px, bz * PX + py); // ABGR
                                    if ((c >>> 24) < 128) continue;
                                    r += c & 0xFF;
                                    g += (c >> 8) & 0xFF;
                                    b += (c >> 16) & 0xFF;
                                    n++;
                                }
                            }
                            if (n * 2 < PX * PX) continue; // mostly nothing drawn: the ground shows
                            acc.put(net.minecraft.core.BlockPos.asLong(tx + bx, 0, tz + bz), new int[]{r / n, g / n, b / n});
                        }
                    }
                } finally {
                    img.close();
                }
            }
        }
        for (long p : job.blocks) {
            int[] c = acc.get(net.minecraft.core.BlockPos.asLong(net.minecraft.core.BlockPos.getX(p), 0, net.minecraft.core.BlockPos.getZ(p)));
            if (c != null) RailFarViewBlocks.setColor(job.core.getLevel(), p, 0xFF000000 | (c[0] << 16) | (c[1] << 8) | c[2]);
        }
    }

    private static boolean anyIn(long[] blocks, int x0, int z0, int w, int h) {
        for (long p : blocks) {
            int x = net.minecraft.core.BlockPos.getX(p), z = net.minecraft.core.BlockPos.getZ(p);
            if (x >= x0 && x < x0 + w && z >= z0 && z < z0 + h) return true;
        }
        return false;
    }

    /** the rail drawn from above over blocks x0..x0+w, z0..z0+h (looking down from {@code topY}); the pixels, row 0 = north */
    private static NativeImage draw(TileEntityLargeRailCore core, int x0, int z0, int w, int h, int topY) {
        int pw = w * PX, ph = h * PX;
        if (target == null) {
            target = new TextureTarget(pw, ph, true, Minecraft.ON_OSX);
        } else if (target.width != pw || target.height != ph) {
            target.resize(pw, ph, Minecraft.ON_OSX);
        }
        if (white == null) {
            NativeImage im = new NativeImage(16, 16, false);
            im.fillRect(0, 0, 16, 16, 0xFFFFFFFF);
            white = new DynamicTexture(im);
        }
        target.setClearColor(0.0F, 0.0F, 0.0F, 0.0F);
        target.clear(Minecraft.ON_OSX);
        target.bindWrite(true);

        Matrix4f oldProj = new Matrix4f(RenderSystem.getProjectionMatrix());
        VertexSorting oldSort = RenderSystem.getVertexSorting();
        float fogStart = RenderSystem.getShaderFogStart(), fogEnd = RenderSystem.getShaderFogEnd();
        // view: from above, x to the right, north (-z) up; the picture covers x0..x0+w, z0..z0+h
        RenderSystem.setProjectionMatrix(new Matrix4f().setOrtho(0.0F, w, -h, 0.0F, 0.05F, 1024.0F), VertexSorting.ORTHOGRAPHIC_Z);
        RenderSystem.setShaderFogStart(Float.MAX_VALUE);
        RenderSystem.setShaderFogEnd(Float.MAX_VALUE);
        Matrix4f view = new Matrix4f().rotateX((float) (Math.PI / 2.0D)).translate(-x0, -topY, -z0);
        LegacyGL.setLightmapOverride(white.getId());
        LegacyGL.begin(view, false);
        try {
            MinecraftForgeClient.setRenderPass(0);
            GL11.glEnable(GL11.GL_TEXTURE_2D);
            GL11.glEnable(GL11.GL_DEPTH_TEST);
            GL11.glEnable(GL11.GL_ALPHA_TEST);
            GL11.glAlphaFunc(GL11.GL_GREATER, 0.1F);
            GL11.glDisable(GL11.GL_BLEND);
            GL11.glDepthMask(true);
            GLHelper.disableLighting(); // flat colours: no directional shading of the top faces
            LegacyGL.setLightmapEnabled(true);
            GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
            // the colours are kept on disk, the snow is not there to stay
            RoadbedSnow.drawWithoutSnow(core, () -> RenderLargeRail.INSTANCE.render(core, core.getX(), core.getY(), core.getZ(), 0.0F, -1, 1.0F));
        } finally {
            MinecraftForgeClient.setRenderPass(-1);
            LegacyGL.end();
            LegacyGL.restoreVanillaState();
            LegacyGL.setLightmapOverride(-1);
            RenderSystem.setProjectionMatrix(oldProj, oldSort);
            RenderSystem.setShaderFogStart(fogStart);
            RenderSystem.setShaderFogEnd(fogEnd);
        }
        NativeImage img = new NativeImage(pw, ph, false);
        RenderSystem.bindTexture(target.getColorTextureId());
        img.downloadTexture(0, false);
        img.flipY(); // GL rows start at the bottom
        return img;
    }
}
