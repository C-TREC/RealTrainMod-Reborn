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

package jp.ngt.rtm.rail;

import jp.ngt.ngtlib.block.BlockUtil;
import jp.ngt.ngtlib.renderer.GLHelper;
import jp.ngt.ngtlib.renderer.IRenderer;
import jp.ngt.ngtlib.renderer.NGTTessellator;
import jp.ngt.ngtlib.renderer.VertexArray2;
import jp.ngt.ngtlib.util.NGTUtilClient;
import jp.ngt.rtm.modelpack.state.ResourceStateRail;
import jp.ngt.rtm.rail.util.RailMap;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import tw.com.c_trec.rtmr.ngtlib.renderer.compat.GL11;
import tw.com.c_trec.rtmr.rail.RoadbedSnow;
import tw.com.c_trec.rtmr.rail.RoadbedSnowLayer;
import tw.com.c_trec.rtmr.rail.StormSnow;

import java.util.ArrayList;
import java.util.List;

/**
 * ISimpleBlockRenderingHandlerが使えなくなったのでBlockEntityとして描画する
 */
@Environment(EnvType.CLIENT)
public final class RenderRailBlock {
    private static final float SNOW_THICKNESS = 0.125F;

    private final List<int[]> blockPosList = new ArrayList<>();

    //VA版
    public void renderRailBlocksVA(TileEntityLargeRailCore tileEntity, double par2, double par4, double par6, float par8) {
        boolean hasGLList = GLHelper.isValid(tileEntity.railBlocks);
        if (!hasGLList) {
            tileEntity.railBlocks = GLHelper.generateVA();
        } else if (tileEntity.shouldRerenderBlock)//再描画
        {
            hasGLList = false;
        }

        if (!hasGLList)//ディスプレイリスト生成
        {
            if (this.renderBlocks(tileEntity, (IRenderer) tileEntity.railBlocks)) {
                tileEntity.shouldRerenderBlock = false;
                hasGLList = true;
            } else {
                tileEntity.shouldRerenderBlock = true;
                hasGLList = false;
            }
        }

        if (hasGLList)//ディスプレイリスト描画
        {
            GL11.glPushMatrix();
            GL11.glTranslatef((float) (par2 - tileEntity.getX()), (float) (par4 - tileEntity.getY()), (float) (par6 - tileEntity.getZ()));
            NGTUtilClient.bindTexture(TextureAtlas.LOCATION_BLOCKS);//ディスプレイリストに入れると生成重い
            ((VertexArray2) tileEntity.railBlocks).render();
            GL11.glPopMatrix();
        }
    }

    //GLList版
    public void renderRailBlocks(TileEntityLargeRailCore tileEntity, double par2, double par4, double par6, float par8) {
        RoadbedSnow.beforeDraw(tileEntity);
        boolean hasGLList = GLHelper.isValid(tileEntity.railBlocks);
        if (!hasGLList) {
            tileEntity.railBlocks = GLHelper.generateGLList(tileEntity.railBlocks);
        } else if (tileEntity.shouldRerenderBlock)//再描画
        {
            hasGLList = false;
        }

        if (!hasGLList)//ディスプレイリスト生成
        {
            NGTTessellator tessellator = NGTTessellator.instance;
            GLHelper.startCompile(tileEntity.railBlocks);
            if (this.renderBlocks(tileEntity, tessellator)) {
                tileEntity.shouldRerenderBlock = false;
                hasGLList = true;
            } else {
                tileEntity.shouldRerenderBlock = true;
                hasGLList = false;
            }
            GLHelper.endCompile();
        }

        if (hasGLList)//ディスプレイリスト描画
        {
            GL11.glPushMatrix();
            GL11.glTranslatef((float) (par2 - tileEntity.getX()), (float) (par4 - tileEntity.getY()), (float) (par6 - tileEntity.getZ()));
            NGTUtilClient.bindTexture(TextureAtlas.LOCATION_BLOCKS);//ディスプレイリストに入れると生成重い
            GLHelper.callList(tileEntity.railBlocks);
            GL11.glPopMatrix();
            StormSnow.draw(tileEntity, par2, par4, par6);
        }
    }

    /**
     * @return 全ブロックの描画に成功
     */
    public boolean renderBlocks(TileEntityLargeRailCore rail, IRenderer renderer) {
        RailMap[] rms = rail.getAllRailMaps();
        if (rms == null) {
            return false;
        }

        boolean flag = true;

        for (RailMap rm : rms) {
            // KaizPatchX draws each rail base block in the world with its own rail's settings (ISBRH
            // RenderBlockLargeRail). Here the core draws the blocks it owns among the KaizPatchX and AppleExtended
            // positions (rails placed by 1.7.10 KaizPatchX, 1.12.2 and this port all have their blocks drawn).
            List<int[]> list = rm.getExistingRailBlockList(rail.getResourceState(), false);
			/*if(!this.checkRailBlock(tileEntity.getWorld(), list))
			{
				break;//ブロック取得失敗時は描画破棄→MissingBlockを描画するよう変更
			}*/
            this.blockPosList.addAll(list);
        }

        if (this.blockPosList.size() < 2) {
            this.blockPosList.clear();
            return false;
        }

        RoadbedSnowLayer snow = RoadbedSnow.layer(rail);
        renderer.startDrawing(GL11.GL_QUADS);
        for (int[] ia : this.blockPosList) {
            Level world = rail.getWorld();
            int x = ia[0];
            int y = ia[1];
            int z = ia[2];
            Block block = BlockUtil.getBlock(world, x, y, z);
            net.minecraft.world.level.block.entity.BlockEntity te = BlockUtil.getTileEntity(world, x, y, z);
            if (te instanceof TileEntityMarker) {
                flag = false;//マーカー置き換え未完了時 (1.12: ClassCastException)
                continue;
            }
            if (!(te instanceof TileEntityLargeRailBase tile)) {
                // KaizPatchX: nothing to draw where there is no rail block. Not loaded yet -> draw again later
                // (AppleExtended retry, without AppleExtended's flat bedrock placeholder)
                if (!chunkLoaded(world, x, z)) {
                    rail.rerenderCount = 1;
                }
                continue;
            }
            BlockOwner owner = owner(rail, tile, world);
            if (owner == BlockOwner.OTHER) {
                continue;// KaizPatchX: drawn once, by the rail it belongs to (overlapping rails / AppleExtended positions of a neighbour)
            }
            if (owner == BlockOwner.OTHER_NOT_LOADED) {
                rail.rerenderCount = 1;// look again once that rail's core is on this client
                continue;
            }
            if (owner == BlockOwner.NO_CORE || !this.renderWorldBlock(rail, renderer, world, x, y, z, block)) {
                // KaizPatchX RenderBlockLargeRail: a rail block without core is drawn as a bedrock block
                rail.rerenderCount = 1;
                this.renderMissingBlock(renderer, world, x, y, z);
            } else if (snow != null) {
                snow.draw(renderer, x, y, z);
            }
        }
        if (snow != null) snow.finish(renderer);

        if (renderer instanceof VertexArray2) {
            if (flag) {
                renderer.draw();
            } else {
                ((VertexArray2) renderer).cancel();//描画失敗時の無駄なDirectBuf生成を防止
            }
        } else {
            renderer.draw();
        }

        this.blockPosList.clear();
        return flag;
    }

    /** whose block a rail block in the block list of a rail core is ({@link #owner}) */
    public enum BlockOwner {
        /** the core's own block: drawn with its settings */
        OWN,
        /** another rail's block: drawn by that rail */
        OTHER,
        /** another rail's block whose core is in a chunk this client does not have yet (it can be 100+ blocks away) */
        OTHER_NOT_LOADED,
        /** a rail block whose core is gone: drawn as a rail block without core (KaizPatchX: bedrock) */
        NO_CORE
    }

    /**
     * Whose block a rail block in the block list of {@code rail} is, told by the core position the block stores, so
     * that a block whose core is not loaded yet is not taken for a rail block without core (drawn as bedrock).
     */
    public static BlockOwner owner(TileEntityLargeRailCore rail, TileEntityLargeRailBase tile, Level world) {
        int[] sp = tile.getStartPoint();
        if (tile == rail || (sp[0] == rail.getX() && sp[1] == rail.getY() && sp[2] == rail.getZ())) {
            return BlockOwner.OWN;
        }
        if (!chunkLoaded(world, sp[0], sp[2])) {
            return BlockOwner.OTHER_NOT_LOADED;
        }
        return tile.getRailCore() != null ? BlockOwner.OTHER : BlockOwner.NO_CORE;
    }

    /**
     * the chunk at block x, z is on this side (ClientLevel#hasChunk is always true: asked of the chunk cache; worlds
     * without one, such as the miniature item's, answer as before)
     */
    private static boolean chunkLoaded(Level world, int x, int z) {
        net.minecraft.world.level.chunk.ChunkSource source = world.getChunkSource();
        return source != null ? source.hasChunk(x >> 4, z >> 4) : world.hasChunkAt(x, z);
    }

    private boolean renderWorldBlock(TileEntityLargeRailCore rail, IRenderer renderer, BlockGetter world, int x, int y, int z, Block block) {
        TileEntityLargeRailBase tile = (TileEntityLargeRailBase) BlockUtil.getTileEntity(world, x, y, z);
        if (tile == null) {
            return false;
        }
        ResourceStateRail prop = rail.getResourceState();
        if (prop.block == Blocks.AIR) {
            return true;
        }

        float[] fa = tile.getBlockHeights(x, y, z, prop.blockHeight, false);
        float y0 = fa[0];
        float y1 = fa[1];
        float y2 = fa[2];
        float y3 = fa[3];

        //renderer.setBrightness(block.getMixedBrightnessForBlock(world, tile.getPos()));
        BlockPos origPos = tile.getBlockPos();
        // 1.12 block.getPackedLightmapCoords(state, world, pos) = world.getCombinedLight(pos, lightValue)
        int brightness = LevelRenderer.getLightColor((net.minecraft.world.level.BlockAndTintGetter) world, origPos);
        renderer.setBrightness(brightness);
        ;

        // no extra thickness for a snow ballast (KaizPatchX has the AppleExtended/1.12
        // "雪の厚み" +0.125 commented out)

        TextureAtlasSprite icon;
        float minU;
        float maxU;
        float maxV;
        float v;

        BlockState sideBlock = BlockUtil.getBlockState(world, x, y, z + 1);
        if (!sideBlock.isSolidRender(world, new BlockPos(x, y, z)) && !(sideBlock.getBlock() instanceof BlockLargeRailBase)) {
            icon = this.getIcon(prop, 3);
            minU = icon.getU0();
            maxU = icon.getU1();
            maxV = icon.getV1();
            v = maxV - icon.getV0();

            renderer.setColor(204, 204, 204, 255);
            renderer.setNormal(0.0F, 0.0F, 1.0F); // face normals for shader packs, see below
            //renderer.setColorOpaque_F(0.8F, 0.8F, 0.8F);
            renderer.addVertexWithUV(x + 0.0F, y + y0, z + 1.0F, minU, maxV - (v * this.getV(y0)));
            renderer.addVertexWithUV(x + 0.0F, y + 0.0F, z + 1.0F, minU, maxV);
            renderer.addVertexWithUV(x + 1.0F, y + 0.0F, z + 1.0F, maxU, maxV);
            renderer.addVertexWithUV(x + 1.0F, y + y1, z + 1.0F, maxU, maxV - (v * this.getV(y1)));
        }

        sideBlock = BlockUtil.getBlockState(world, x + 1, y, z);
        if (!sideBlock.isSolidRender(world, new BlockPos(x, y, z)) && !(sideBlock.getBlock() instanceof BlockLargeRailBase)) {
            icon = this.getIcon(prop, 5);
            minU = icon.getU0();
            maxU = icon.getU1();
            maxV = icon.getV1();
            v = maxV - icon.getV0();

            renderer.setColor(153, 153, 153, 255);
            renderer.setNormal(1.0F, 0.0F, 0.0F);
            //renderer.setColorOpaque_F(0.6F, 0.6F, 0.6F);
            renderer.addVertexWithUV(x + 1.0F, y + y1, z + 1.0F, minU, maxV - (v * this.getV(y1)));
            renderer.addVertexWithUV(x + 1.0F, y + 0.0F, z + 1.0F, minU, maxV);
            renderer.addVertexWithUV(x + 1.0F, y + 0.0F, z + 0.0F, maxU, maxV);
            renderer.addVertexWithUV(x + 1.0F, y + y2, z + 0.0F, maxU, maxV - (v * this.getV(y2)));
        }

        sideBlock = BlockUtil.getBlockState(world, x, y, z - 1);
        if (!sideBlock.isSolidRender(world, new BlockPos(x, y, z)) && !(sideBlock.getBlock() instanceof BlockLargeRailBase)) {
            icon = this.getIcon(prop, 2);
            minU = icon.getU0();
            maxU = icon.getU1();
            maxV = icon.getV1();
            v = maxV - icon.getV0();

            renderer.setColor(204, 204, 204, 255);
            renderer.setNormal(0.0F, 0.0F, -1.0F);
            //renderer.setColorOpaque_F(0.8F, 0.8F, 0.8F);
            renderer.addVertexWithUV(x + 1.0F, y + y2, z + 0.0F, minU, maxV - (v * this.getV(y2)));
            renderer.addVertexWithUV(x + 1.0F, y + 0.0F, z + 0.0F, minU, maxV);
            renderer.addVertexWithUV(x + 0.0F, y + 0.0F, z + 0.0F, maxU, maxV);
            renderer.addVertexWithUV(x + 0.0F, y + y3, z + 0.0F, maxU, maxV - (v * this.getV(y3)));
        }

        sideBlock = BlockUtil.getBlockState(world, x - 1, y, z);
        if (!sideBlock.isSolidRender(world, new BlockPos(x, y, z)) && !(sideBlock.getBlock() instanceof BlockLargeRailBase)) {
            icon = this.getIcon(prop, 4);
            minU = icon.getU0();
            maxU = icon.getU1();
            maxV = icon.getV1();
            v = maxV - icon.getV0();

            renderer.setColor(153, 153, 153, 255);
            renderer.setNormal(-1.0F, 0.0F, 0.0F);
            //renderer.setColorOpaque_F(0.6F, 0.6F, 0.6F);
            renderer.addVertexWithUV(x + 0.0F, y + y3, z + 0.0F, minU, maxV - (v * this.getV(y3)));
            renderer.addVertexWithUV(x + 0.0F, y + 0.0F, z + 0.0F, minU, maxV);
            renderer.addVertexWithUV(x + 0.0F, y + 0.0F, z + 1.0F, maxU, maxV);
            renderer.addVertexWithUV(x + 0.0F, y + y0, z + 1.0F, maxU, maxV - (v * this.getV(y0)));
        }

        //上面
        {
            icon = this.getIcon(prop, 1);
            minU = icon.getU0();
            maxU = icon.getU1();
            maxV = icon.getV1();
            v = maxV - icon.getV0();

            renderer.setColor(255, 255, 255, 255);
            topNormal(renderer, y0, y1, y2, y3);
            //renderer.setColorOpaque_F(1.0F, 1.0F, 1.0F);
            renderer.addVertexWithUV(x + 0.0F, y + y0, z + 1.0F, minU, maxV - v);
            renderer.addVertexWithUV(x + 1.0F, y + y1, z + 1.0F, minU, maxV);
            renderer.addVertexWithUV(x + 1.0F, y + y2, z + 0.0F, maxU, maxV);
            renderer.addVertexWithUV(x + 0.0F, y + y3, z + 0.0F, maxU, maxV - v);
        }

        //下面
        sideBlock = BlockUtil.getBlockState(world, x, y - 1, z);
        if (!sideBlock.isSolidRender(world, new BlockPos(x, y, z))) {
            icon = this.getIcon(prop, 0);
            minU = icon.getU0();
            maxU = icon.getU1();
            maxV = icon.getV1();
            v = maxV - icon.getV0();

            renderer.setColor(127, 127, 127, 255);
            renderer.setNormal(0.0F, -1.0F, 0.0F);
            //renderer.setColorOpaque_F(0.5F, 0.5F, 0.5F);
            renderer.addVertexWithUV(x + 0.0F, y, z + 0.0F, minU, maxV - v);
            renderer.addVertexWithUV(x + 1.0F, y, z + 0.0F, minU, maxV);
            renderer.addVertexWithUV(x + 1.0F, y, z + 1.0F, maxU, maxV);
            renderer.addVertexWithUV(x + 0.0F, y, z + 1.0F, maxU, maxV - v);
        }

        return true;
    }

    /** RenderBlockLargeRail renderStandardBlock(Blocks.bedrock) - a full block (AppleExtended: a flat top at 0.0625) */
    private void renderMissingBlock(IRenderer renderer, BlockGetter world, int x, int y, int z) {
        TextureAtlasSprite icon = this.getIcon(Blocks.BEDROCK, 0, 1);
        float u0 = icon.getU0();
        float u1 = icon.getU1();
        float v0 = icon.getV0();
        float v1 = icon.getV1();
        renderer.setBrightness(LevelRenderer.getLightColor((net.minecraft.world.level.BlockAndTintGetter) world, new BlockPos(x, y, z).above()));
        float x0 = x, x1 = x + 1.0F, y0 = y, y1 = y + 1.0F, z0 = z, z1 = z + 1.0F;
        renderer.setColor(255, 255, 255, 255);//上面
        renderer.setNormal(0.0F, 1.0F, 0.0F);
        renderer.addVertexWithUV(x0, y1, z1, u0, v1);
        renderer.addVertexWithUV(x1, y1, z1, u1, v1);
        renderer.addVertexWithUV(x1, y1, z0, u1, v0);
        renderer.addVertexWithUV(x0, y1, z0, u0, v0);
        renderer.setColor(127, 127, 127, 255);//下面
        renderer.setNormal(0.0F, -1.0F, 0.0F);
        renderer.addVertexWithUV(x0, y0, z0, u0, v0);
        renderer.addVertexWithUV(x1, y0, z0, u1, v0);
        renderer.addVertexWithUV(x1, y0, z1, u1, v1);
        renderer.addVertexWithUV(x0, y0, z1, u0, v1);
        renderer.setColor(204, 204, 204, 255);//z
        renderer.setNormal(0.0F, 0.0F, 1.0F);
        renderer.addVertexWithUV(x0, y1, z1, u0, v0);
        renderer.addVertexWithUV(x0, y0, z1, u0, v1);
        renderer.addVertexWithUV(x1, y0, z1, u1, v1);
        renderer.addVertexWithUV(x1, y1, z1, u1, v0);
        renderer.setNormal(0.0F, 0.0F, -1.0F);
        renderer.addVertexWithUV(x1, y1, z0, u0, v0);
        renderer.addVertexWithUV(x1, y0, z0, u0, v1);
        renderer.addVertexWithUV(x0, y0, z0, u1, v1);
        renderer.addVertexWithUV(x0, y1, z0, u1, v0);
        renderer.setColor(153, 153, 153, 255);//x
        renderer.setNormal(1.0F, 0.0F, 0.0F);
        renderer.addVertexWithUV(x1, y1, z1, u0, v0);
        renderer.addVertexWithUV(x1, y0, z1, u0, v1);
        renderer.addVertexWithUV(x1, y0, z0, u1, v1);
        renderer.addVertexWithUV(x1, y1, z0, u1, v0);
        renderer.setNormal(-1.0F, 0.0F, 0.0F);
        renderer.addVertexWithUV(x0, y1, z0, u0, v0);
        renderer.addVertexWithUV(x0, y0, z0, u0, v1);
        renderer.addVertexWithUV(x0, y0, z1, u1, v1);
        renderer.addVertexWithUV(x0, y1, z1, u1, v0);
    }

    private TextureAtlasSprite getIcon(Block block, int meta, int side) {
        BlockState state = BlockUtil.getStateFromMeta(block, meta);
        // 1.12 BlockModelShapes#getTexture(state) = the particle texture of the model
        return Minecraft.getInstance().getBlockRenderer().getBlockModelShaper().getParticleIcon(state);
    }

    /** the ballast state (vanilla 1.12 names resolve through the flattening table) */
    private TextureAtlasSprite getIcon(ResourceStateRail prop, int side) {
        return Minecraft.getInstance().getBlockRenderer().getBlockModelShaper().getParticleIcon(prop.getBlockState());
    }

    /**
     * the ballast faces carry their own normals. 1.12 drew them without (lighting is
     * off for them, the side shading is in the vertex colours), so every face took whatever normal was current; with a
     * shader pack, which lights and shadows by the vertex normal (shadow lookup offset along it), the side faces got the
     * light and shadow of an upward face, shadows on them shifted away from where they meet the ground. Without a shader
     * pack nothing changes (lighting off).
     * The top face is sloped when its corner heights differ: the normal of its plane (corners 0 (x, z+1), 1 (x+1, z+1),
     * 2 (x+1, z), 3 (x, z)).
     */
    public static void topNormal(IRenderer renderer, float y0, float y1, float y2, float y3) {
        // diagonals d1 = c2 - c0 = (1, y2 - y0, -1), d2 = c3 - c1 = (-1, y3 - y1, -1); n = d2 x d1 (upward)
        float ax = -1.0F, ay = y3 - y1, az = -1.0F, bx = 1.0F, by = y2 - y0, bz = -1.0F;
        float nx = ay * bz - az * by, ny = az * bx - ax * bz, nz = ax * by - ay * bx;
        float l = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
        if (ny < 0.0F) l = -l;
        if (Math.abs(l) < 1.0E-6F) renderer.setNormal(0.0F, 1.0F, 0.0F);
        else renderer.setNormal(nx / l, ny / l, nz / l);
    }

    private float getV(float par1) {
        return par1 > 1.0F ? 1.0F : (par1 < 0.0F ? 0.0F : par1);
    }

    @Deprecated
    /**道床位置のBlockEntityが取得可能か*/
    private boolean checkRailBlock(Level world, List<int[]> list) {
        for (int[] pos : list) {
            TileEntityLargeRailBase tile = (TileEntityLargeRailBase) BlockUtil.getTileEntity(world, pos[0], pos[1], pos[2]);
            if (tile == null) {
                return false;
            }
            TileEntityLargeRailCore core = tile.getRailCore();
            if (core == null) {
                return false;
            }
        }
        return true;
    }
}
