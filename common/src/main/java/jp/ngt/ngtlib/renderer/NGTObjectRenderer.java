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

package jp.ngt.ngtlib.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import jp.ngt.ngtlib.block.BlockSet;
import jp.ngt.ngtlib.block.NGTObject;
import jp.ngt.ngtlib.io.NGTLog;
import tw.com.c_trec.rtmr.ngtlib.renderer.compat.GL11;
import tw.com.c_trec.rtmr.ngtlib.renderer.compat.LegacyGL;
import tw.com.c_trec.rtmr.ngtlib.renderer.compat.TileEntitySpecialRenderer;
import jp.ngt.ngtlib.world.IBlockAccessNGT;
import jp.ngt.ngtlib.world.NGTWorld;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ItemBlockRenderTypes;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.DoublePlantBlock;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import org.joml.Matrix3f;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Draws an {@link NGTObject} (blocks of a fake world) through the legacy GL layer.
 * <p>
 * 1.12 filled a BLOCK-format BufferBuilder with BlockRendererDispatcher#renderBlock and uploaded it (inside the
 * caller's display list). Here the 1.20 block renderer ({@link BlockRenderDispatcher#renderBatched} for MODEL blocks,
 * {@link BlockRenderDispatcher#renderLiquid} for liquid blocks) writes into one {@link LegacyGL.Mesh} with the same
 * attributes: position, vertex colour (face shade, AO, tint), block atlas uv, per-vertex lightmap from the fake world.
 * The 1.12 getActualState (fence / pane / wall / stairs connections, snowy grass, redstone ...) is the vanilla shape
 * update against the six neighbours in the fake world (the world upgrade does the same); a result that would replace
 * the block (unsupported torch, half door ...) is ignored, as getActualState never removed blocks.
 * 1.12 render layers: pass 0 = SOLID / CUTOUT_MIPPED / CUTOUT, pass 1 = TRANSLUCENT (1.20 tripwire is 1.12 translucent).
 */
@Environment(EnvType.CLIENT)
public class NGTObjectRenderer {
    public static final NGTObjectRenderer INSTANCE = new NGTObjectRenderer();

    private static final RandomSource RANDOM = RandomSource.create();
    private static final MultiBufferSource.BufferSource BUFFERS = MultiBufferSource.immediate(new com.mojang.blaze3d.vertex.BufferBuilder(0x10000));
    private static final Set<Class<?>> LOGGED = new HashSet<>();

    private NGTObjectRenderer() {
    }

    /**
     * @param par1
     * @param par2
     * @param changeLightting
     * @param mode            0:ミニチュア, 1:彫刻
     *                        <br>
     *                        <br>
     *                        ブロックの一括描画<br>
     *                        ※テクスチャバインドは行わない
     */
    public void renderNGTObject(IBlockAccessNGT par1, NGTObject par2, boolean changeLightting, int mode, int pass) {
        GL11.glPushMatrix();
        if (changeLightting) {
            GLHelper.disableLighting();//これないと若干暗くなる
        }
        GL11.glEnable(GL11.GL_ALPHA_TEST);//ガラスや鉄柵が不透明になる

        boolean isSculpture = (mode == 1 && par2.xSize == par2.ySize && par2.xSize == par2.zSize);

        if (isSculpture) {
            float f0 = (float) par2.xSize;
            GL11.glScalef(f0, f0, f0);
        }

        if (pass == 1) {
            GL11.glAlphaFunc(GL11.GL_GREATER, 0.1F);
            GL11.glEnable(GL11.GL_BLEND);
            // 1.12 OpenGlHelper.glBlendFunc(SRC_ALPHA, ONE_MINUS_SRC_ALPHA, ONE, ZERO): the alpha factors only
            // change the destination alpha channel
            GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
        }

        NGTTessellator tessellator = NGTTessellator.instance;
        MeshConsumer renderer = null;

        if (isSculpture) {
            tessellator.startDrawingQuads();
        } else {
            renderer = new MeshConsumer(LegacyGL.begin(GL11.GL_QUADS));
        }

        for (int i = 0; i < par2.xSize; ++i) {
            for (int j = 0; j < par2.ySize; ++j) {
                for (int k = 0; k < par2.zSize; ++k) {
                    BlockSet set = par1.getBlockSet(i, j, k);
                    BlockState state = set.toBlockState();
                    RenderType layer = getBlockLayer(state);
                    boolean renderFlag = false;
                    //CUTOUT_MIPPED:ガラス、葉、Pane
                    //CUTOUT:ベッド、ドア、草、レール
                    //TRANSLUCENT:液体、ステンドグラス、氷
                    //canRenderInLayer(layer)は内部で単純比較してるだけ
                    if (pass == 0) {
                        renderFlag = (layer == RenderType.solid())
                                || (layer == RenderType.cutoutMipped())
                                || (layer == RenderType.cutout());
                    } else if (pass == 1) {
                        renderFlag = isTranslucent(state);
                    }

                    if (!state.isAir() && renderFlag) {
                        if (isSculpture) {
                            this.renderBlockAsSculpture(par1, set, par2, i, j, k);
                        } else {
                            this.renderBlockByRenderer(par1, renderer, set, i, j, k);
                        }
                    }
                }
            }
        }

        if (isSculpture) {
            tessellator.draw();
        } else {
            renderer.mesh.end();
        }

        if (pass == 1) {
            GL11.glDisable(GL11.GL_BLEND);
        }

        if (changeLightting) {
            GLHelper.enableLighting();
        }
        GL11.glPopMatrix();
    }

    /** 1.12 Block#getBlockLayer: liquids by their fluid (water translucent, lava solid), other blocks by the chunk layer */
    private static RenderType getBlockLayer(BlockState state) {
        if (state.getBlock() instanceof LiquidBlock) {
            return ItemBlockRenderTypes.getRenderLayer(state.getFluidState());
        }
        return ItemBlockRenderTypes.getChunkRenderType(state);
    }

    /**
     * 1.12 getActualState: neighbour-dependent properties from the fake world (see class comment). Exceptions of a
     * block's shape update keep the stored state (1.12 renderBlock caught getActualState exceptions the same way).
     */
    public static BlockState getActualState(BlockGetter world, BlockPos pos, BlockState state) {
        // the two-block blocks keep half of their 1.12 state in the other half (1.12 BlockDoor / BlockDoublePlant
        // getActualState; the vanilla world upgrade merges them the same way)
        if (state.getBlock() instanceof DoorBlock) {
            return getActualDoorState(world, pos, state);
        }
        if (state.getBlock() instanceof DoublePlantBlock && state.getValue(DoublePlantBlock.HALF) == DoubleBlockHalf.UPPER) {
            BlockState below = world.getBlockState(pos.below());
            if (below.getBlock() instanceof DoublePlantBlock && below.getValue(DoublePlantBlock.HALF) == DoubleBlockHalf.LOWER) {
                // 1.12: VARIANT of the lower half (all double plants were one block)
                return below.getBlock().defaultBlockState().setValue(DoublePlantBlock.HALF, DoubleBlockHalf.UPPER);
            }
            return state;
        }
        if (!(world instanceof LevelAccessor level)) {
            return state;
        }
        BlockState actual = state;
        try {
            for (Direction dir : Direction.values()) {
                BlockPos np = pos.relative(dir);
                BlockState updated = actual.updateShape(dir, level.getBlockState(np), level, pos, np);
                if (updated.getBlock() == state.getBlock()) {
                    actual = updated;
                }
            }
        } catch (Exception e) {
            return state;
        }
        return actual;
    }

    /**
     * 1.12 BlockDoor#getActualState: the lower half takes HINGE / POWERED from the upper half, the upper half takes
     * FACING / OPEN from the lower half (when the other half is the same door)
     */
    private static BlockState getActualDoorState(BlockGetter world, BlockPos pos, BlockState state) {
        if (state.getValue(DoorBlock.HALF) == DoubleBlockHalf.LOWER) {
            BlockState up = world.getBlockState(pos.above());
            if (up.getBlock() == state.getBlock()) {
                state = state.setValue(DoorBlock.HINGE, up.getValue(DoorBlock.HINGE)).setValue(DoorBlock.POWERED, up.getValue(DoorBlock.POWERED));
            }
        } else {
            BlockState down = world.getBlockState(pos.below());
            if (down.getBlock() == state.getBlock()) {
                state = state.setValue(DoorBlock.FACING, down.getValue(DoorBlock.FACING)).setValue(DoorBlock.OPEN, down.getValue(DoorBlock.OPEN));
            }
        }
        return state;
    }

    private void renderBlockByRenderer(IBlockAccessNGT accessor, MeshConsumer renderer, BlockSet blockSet, int x, int y, int z) {
        renderBlock(accessor, blockSet.toBlockState(), new BlockPos(x, y, z), renderer);
    }

    /**
     * 1.12 {@code BlockRendererDispatcher#renderBlock(state, pos, world, buffer)}: the actual state, then the block
     * model (MODEL) or the liquid renderer (liquid blocks) at {@code pos}; other render types draw nothing.
     */
    public static void renderBlock(IBlockAccessNGT accessor, BlockState stored, BlockPos pos, VertexConsumer renderer) {
        BlockRenderDispatcher dispatcher = Minecraft.getInstance().getBlockRenderer();
        int x = pos.getX();
        int y = pos.getY();
        int z = pos.getZ();
        BlockState state = getActualState(accessor, pos, stored);
        try {
            if (state.getBlock() instanceof LiquidBlock) {
                // 1.12 EnumBlockRenderType.LIQUID: BlockFluidRenderer at the block position. 1.20 writes chunk
                // section relative positions (pos & 15), the consumer adds the section origin back.
                FluidState fluid = state.getFluidState();
                if (!fluid.isEmpty()) {
                    dispatcher.renderLiquid(pos, accessor, new OffsetConsumer(renderer, x & ~15, y & ~15, z & ~15), state, fluid);
                }
            } else if (state.getRenderShape() == RenderShape.MODEL) {
                PoseStack poseStack = new PoseStack();
                poseStack.translate((float) x, (float) y, (float) z);
                dispatcher.renderBatched(state, pos, accessor, poseStack, renderer, true, RANDOM);
            }
            // ENTITYBLOCK_ANIMATED (chests ...), INVISIBLE: nothing, as 1.12 renderBlock
        } catch (Exception e) {
            // 1.12 renderBlock threw a ReportedException (crash) here
            // 1.12 crashed with "Tesselating block in world"; logged once per block class and skipped here
            if (LOGGED.add(state.getBlock().getClass())) {
                NGTLog.debug("[NGTLib] NGTObjectRenderer: failed to render %s", state);
                e.printStackTrace();
            }
        }
    }

    /** drawn in pass 1, the others in pass 0 */
    public static boolean isTranslucent(BlockState state) {
        RenderType layer = getBlockLayer(state);
        return layer == RenderType.translucent() || layer == RenderType.tripwire();
    }

    /**
     * the model of {@code state} at the origin, coloured and lit as a chunk would show it at {@code pos} of the world
     * (GL_LIGHTING has to be off: the shade of each face is in its colours)
     */
    public static void renderBlockInWorld(BlockAndTintGetter world, BlockState state, BlockPos pos) {
        if (state.getRenderShape() != RenderShape.MODEL) return;
        // through the tessellator: a record of the call (RetainedCache) can keep its geometry
        NGTTessellator tessellator = NGTTessellator.instance;
        tessellator.startDrawingQuads();
        Minecraft.getInstance().getBlockRenderer().renderBatched(state, pos, world, new PoseStack(), new TessellatorConsumer(tessellator), true, RANDOM);
        tessellator.draw();
    }

    private void renderBlockAsSculpture(BlockGetter accessor, BlockSet set, NGTObject ngto, int x, int y, int z) {
        GL11.glPushMatrix();

        BlockState state = set.toBlockState();
        float f0 = (float) ngto.xSize;
        float scale = 1.0F / f0;//1ブロック当りの大きさ
        float minX = (float) x / f0;
        float minY = (float) y / f0;
        float minZ = (float) z / f0;
        float maxX = minX + scale;
        float maxY = minY + scale;
        float maxZ = minZ + scale;
        NGTTessellator tessellator = NGTTessellator.instance;

        TextureAtlasSprite icon;
        float uDif;
        float minU;
        float maxU;
        float vDif;
        float minV;
        float maxV;

        if (shouldSideBeRendered(state, accessor, new BlockPos(x, y - 1, z), Direction.DOWN)) {
            icon = this.getIcon(state, 0);
            uDif = icon.getU1() - icon.getU0();
            minU = icon.getU0() + maxX * uDif;
            maxU = icon.getU0() + minX * uDif;
            vDif = icon.getV1() - icon.getV0();
            minV = icon.getV0() + minZ * vDif;
            maxV = icon.getV0() + maxZ * vDif;

            tessellator.setColorOpaque_F(0.5F, 0.5F, 0.5F);
            tessellator.addVertexWithUV(minX, minY, minZ, minU, maxV);
            tessellator.addVertexWithUV(maxX, minY, minZ, maxU, maxV);
            tessellator.addVertexWithUV(maxX, minY, maxZ, maxU, minV);
            tessellator.addVertexWithUV(minX, minY, maxZ, minU, minV);
        }

        if (shouldSideBeRendered(state, accessor, new BlockPos(x, y + 1, z), Direction.UP)) {
            icon = this.getIcon(state, 1);
            uDif = icon.getU1() - icon.getU0();
            minU = icon.getU0() + maxX * uDif;
            maxU = icon.getU0() + minX * uDif;
            vDif = icon.getV1() - icon.getV0();
            minV = icon.getV0() + maxZ * vDif;
            maxV = icon.getV0() + minZ * vDif;

            tessellator.setColorOpaque_F(1.0F, 1.0F, 1.0F);
            tessellator.addVertexWithUV(minX, maxY, maxZ, maxU, minV);
            tessellator.addVertexWithUV(maxX, maxY, maxZ, minU, minV);
            tessellator.addVertexWithUV(maxX, maxY, minZ, minU, maxV);
            tessellator.addVertexWithUV(minX, maxY, minZ, maxU, maxV);
        }

        if (shouldSideBeRendered(state, accessor, new BlockPos(x, y, z - 1), Direction.NORTH)) {
            icon = this.getIcon(state, 2);
            uDif = icon.getU1() - icon.getU0();
            minU = icon.getU1() - maxX * uDif;
            maxU = icon.getU1() - minX * uDif;
            vDif = icon.getV1() - icon.getV0();
            minV = icon.getV1() - maxY * vDif;
            maxV = icon.getV1() - minY * vDif;

            tessellator.setColorOpaque_F(0.8F, 0.8F, 0.8F);
            tessellator.addVertexWithUV(maxX, maxY, minZ, minU, minV);
            tessellator.addVertexWithUV(maxX, minY, minZ, minU, maxV);
            tessellator.addVertexWithUV(minX, minY, minZ, maxU, maxV);
            tessellator.addVertexWithUV(minX, maxY, minZ, maxU, minV);
        }

        if (shouldSideBeRendered(state, accessor, new BlockPos(x, y, z + 1), Direction.SOUTH)) {
            icon = this.getIcon(state, 3);
            uDif = icon.getU1() - icon.getU0();
            minU = icon.getU0() + minX * uDif;
            maxU = icon.getU0() + maxX * uDif;
            vDif = icon.getV1() - icon.getV0();
            minV = icon.getV1() - maxY * vDif;
            maxV = icon.getV1() - minY * vDif;

            tessellator.setColorOpaque_F(0.8F, 0.8F, 0.8F);
            tessellator.addVertexWithUV(minX, maxY, maxZ, minU, minV);
            tessellator.addVertexWithUV(minX, minY, maxZ, minU, maxV);
            tessellator.addVertexWithUV(maxX, minY, maxZ, maxU, maxV);
            tessellator.addVertexWithUV(maxX, maxY, maxZ, maxU, minV);
        }

        if (shouldSideBeRendered(state, accessor, new BlockPos(x - 1, y, z), Direction.WEST)) {
            icon = this.getIcon(state, 4);
            uDif = icon.getU1() - icon.getU0();
            minU = icon.getU0() + minZ * uDif;
            maxU = icon.getU0() + maxZ * uDif;
            vDif = icon.getV1() - icon.getV0();
            minV = icon.getV1() - maxY * vDif;
            maxV = icon.getV1() - minY * vDif;

            tessellator.setColorOpaque_F(0.6F, 0.6F, 0.6F);
            tessellator.addVertexWithUV(minX, maxY, minZ, minU, minV);
            tessellator.addVertexWithUV(minX, minY, minZ, minU, maxV);
            tessellator.addVertexWithUV(minX, minY, maxZ, maxU, maxV);
            tessellator.addVertexWithUV(minX, maxY, maxZ, maxU, minV);
        }

        if (shouldSideBeRendered(state, accessor, new BlockPos(x + 1, y, z), Direction.EAST)) {
            icon = this.getIcon(state, 5);
            uDif = icon.getU1() - icon.getU0();
            minU = icon.getU1() - maxZ * uDif;
            maxU = icon.getU1() - minZ * uDif;
            vDif = icon.getV1() - icon.getV0();
            minV = icon.getV1() - maxY * vDif;
            maxV = icon.getV1() - minY * vDif;

            tessellator.setColorOpaque_F(0.6F, 0.6F, 0.6F);
            tessellator.addVertexWithUV(maxX, maxY, maxZ, minU, minV);
            tessellator.addVertexWithUV(maxX, minY, maxZ, minU, maxV);
            tessellator.addVertexWithUV(maxX, minY, minZ, maxU, maxV);
            tessellator.addVertexWithUV(maxX, maxY, minZ, maxU, minV);
        }

        GL11.glPopMatrix();
    }

    /**
     * 1.12 {@code state.shouldSideBeRendered(accessor, pos, side)} as NGTLib called it: with the neighbour position
     * (so the face test looks one block further, a 1.12 quirk kept here)
     */
    private static boolean shouldSideBeRendered(BlockState state, BlockGetter accessor, BlockPos pos, Direction side) {
        return Block.shouldRenderFace(state, accessor, pos, side, pos.relative(side));
    }

    private TextureAtlasSprite getIcon(BlockState state, int side) {
        BakedModel model = Minecraft.getInstance().getBlockRenderer().getBlockModelShaper().getBlockModel(state);
        RANDOM.setSeed(0L);
        List<BakedQuad> list = model.getQuads(state, Direction.from3DDataValue(side), RANDOM);
        return list.isEmpty() ? model.getParticleIcon() : list.get(0).getSprite();
        //return Minecraft.getMinecraft().getBlockRendererDispatcher().getBlockModelShapes().getTexture(state);
    }

    public void renderTileEntities(NGTWorld par1, float par8, int pass) {
        if (!par1.tileEntityLoaded) {
            this.loadTileEntity(par1);
            par1.tileEntityLoaded = true;
        }

        for (BlockEntity tile : par1.getTileEntityList()) {
            BlockPos pos = tile.getBlockPos();
            // unlike 1.12, every block entity starts from the GL state the caller set (lightmap coordinates, lighting,
            // colour ...). 1.12 drew them one after another in the same state, so a renderer that left its own state
            // behind changed the next one: the rail renderer sets the lightmap per rail section and leaves the last one
            // (0 for a section outside the miniature), which drew the line poles / signal posts after it black.
            LegacyGL.pushAttrib();
            try {
                this.renderTileEntityByRenderer(tile, pos.getX(), pos.getY(), pos.getZ(), par8, pass);
            } finally {
                LegacyGL.popAttrib();
            }
        }
    }

    private void loadTileEntity(NGTWorld par1) {
        List<BlockEntity> list = new ArrayList<BlockEntity>();

        for (int i = 0; i < par1.blockObject.xSize; ++i) {
            for (int j = 0; j < par1.blockObject.ySize; ++j) {
                for (int k = 0; k < par1.blockObject.zSize; ++k) {
                    BlockEntity tile = par1.getBlockEntity(new BlockPos(i, j, k));
                    if (tile != null && Minecraft.getInstance().getBlockEntityRenderDispatcher().getRenderer(tile) != null) {
                        list.add(tile);
                    }
                }
            }
        }

        par1.setTileEntityList(list);
    }

    /**
     * 1.12 {@code renderer.render(tile, x, y, z, partialTicks, 0, 1.0F)} at the current GL matrix with the current
     * lightmap. 1.12-style RTM renderers ({@link TileEntitySpecialRenderer}) are called the same way; vanilla 1.20
     * block entity renderers draw with a PoseStack of the current legacy modelview (pass 0, as 1.12
     * TileEntity#shouldRenderInPass).
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public void renderTileEntityByRenderer(BlockEntity tile, double par2, double par4, double par6, float par8, int pass) {
        BlockEntityRenderer renderer = Minecraft.getInstance().getBlockEntityRenderDispatcher().getRenderer(tile);
        if (renderer == null) {
            return;
        }

        try {
            if (renderer instanceof TileEntitySpecialRenderer tesr) {
                if (TileEntitySpecialRenderer.shouldRenderInPass(tile, pass)) {
                    tesr.render(tile, par2, par4, par6, par8, 0, 1.0F);
                }
            } else if (pass == 0) {
                PoseStack poseStack = legacyPoseStack();
                poseStack.translate(par2, par4, par6);
                renderer.render(tile, par8, poseStack, BUFFERS, LegacyGL.packedLight(), OverlayTexture.NO_OVERLAY);
                BUFFERS.endBatch();
                LegacyGL.restoreVanillaState();
            }
        } catch (Exception e) {
            // 1.12: e.printStackTrace() every frame; here: once per tile entity class
            if (LOGGED.add(tile.getClass())) {
                e.printStackTrace();
            }
        }
    }

    /** a PoseStack whose pose is the current legacy modelview (the space vanilla render types draw in) */
    private static PoseStack legacyPoseStack() {
        Matrix4f mv = LegacyGL.modelView();
        PoseStack poseStack = new PoseStack();
        poseStack.last().pose().set(mv);
        poseStack.last().normal().set(LegacyGL.normalMatrix(mv, new Matrix3f()));
        return poseStack;
    }

    public void renderEntities(NGTWorld par1, float par8, int pass) {
        List<Entity> list = par1.getEntityList();
        for (int i = 0; i < list.size(); ++i) {
            Entity entity = list.get(i);
            if (!entity.isRemoved()) {
                this.renderEntityByRenderer(entity, par8, pass);
            }
        }
    }

    public void renderEntityByRenderer(Entity entity, float par8, int pass) {
        if (pass != 0) {
            return; // 1.12 Entity#shouldRenderInPass
        }

        //RenderManager.instance.renderEntitySimple(entity, par8);
        double d0 = entity.xOld + (entity.getX() - entity.xOld) * (double) par8;
        double d1 = entity.yOld + (entity.getY() - entity.yOld) * (double) par8;
        double d2 = entity.zOld + (entity.getZ() - entity.zOld) * (double) par8;
        float f1 = entity.yRotO + (entity.getYRot() - entity.yRotO) * par8;

        int i = entity.isOnFire() ? 15728880 : LegacyGL.packedLight();
        GLHelper.setBrightness(i);
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);

        try {
            Minecraft.getInstance().getEntityRenderDispatcher().render(entity, d0, d1, d2, f1, par8, legacyPoseStack(), BUFFERS, i);
            BUFFERS.endBatch();
            LegacyGL.restoreVanillaState();
        } catch (Exception e) {
            if (LOGGED.add(entity.getClass())) {
                e.printStackTrace();
            }
        }
    }

    /** VertexConsumer of the 1.20 block renderer feeding a legacy GL mesh (attributes as the 1.12 BLOCK format) */
    private static final class MeshConsumer implements VertexConsumer {
        final LegacyGL.Mesh mesh;
        private double x, y, z;

        MeshConsumer(LegacyGL.Mesh mesh) {
            this.mesh = mesh;
        }

        @Override
        public VertexConsumer vertex(double x, double y, double z) {
            this.x = x;
            this.y = y;
            this.z = z;
            return this;
        }

        @Override
        public VertexConsumer color(int r, int g, int b, int a) {
            this.mesh.color(r, g, b, a);
            return this;
        }

        @Override
        public VertexConsumer uv(float u, float v) {
            this.mesh.tex(u, v);
            return this;
        }

        @Override
        public VertexConsumer overlayCoords(int u, int v) {
            return this;
        }

        @Override
        public VertexConsumer uv2(int u, int v) {
            this.mesh.brightness((v & 0xFFFF) << 16 | (u & 0xFFFF));
            return this;
        }

        @Override
        public VertexConsumer normal(float x, float y, float z) {
            this.mesh.normal(x, y, z);
            return this;
        }

        @Override
        public void endVertex() {
            this.mesh.vertex(this.x, this.y, this.z);
        }

        @Override
        public void defaultColor(int r, int g, int b, int a) {
        }

        @Override
        public void unsetDefaultColor() {
        }
    }

    /** the tessellator wants the position of a vertex last */
    private static final class TessellatorConsumer implements VertexConsumer {
        private final NGTTessellator tessellator;
        private float x, y, z;

        TessellatorConsumer(NGTTessellator tessellator) {
            this.tessellator = tessellator;
        }

        @Override
        public VertexConsumer vertex(double x, double y, double z) {
            this.x = (float) x;
            this.y = (float) y;
            this.z = (float) z;
            return this;
        }

        @Override
        public VertexConsumer color(int r, int g, int b, int a) {
            this.tessellator.setColor(r, g, b, a);
            return this;
        }

        @Override
        public VertexConsumer uv(float u, float v) {
            this.tessellator.setTextureUV(u, v);
            return this;
        }

        @Override
        public VertexConsumer overlayCoords(int u, int v) {
            return this;
        }

        @Override
        public VertexConsumer uv2(int u, int v) {
            this.tessellator.setBrightness((v & 0xFFFF) << 16 | (u & 0xFFFF));
            return this;
        }

        @Override
        public VertexConsumer normal(float x, float y, float z) {
            this.tessellator.setNormal(x, y, z);
            return this;
        }

        @Override
        public void endVertex() {
            this.tessellator.addVertex(this.x, this.y, this.z);
        }

        @Override
        public void defaultColor(int r, int g, int b, int a) {
        }

        @Override
        public void unsetDefaultColor() {
        }
    }

    /** adds the chunk section origin back to the section relative positions of the 1.20 liquid renderer */
    private static final class OffsetConsumer implements VertexConsumer {
        private final VertexConsumer parent;
        private final double ox, oy, oz;

        OffsetConsumer(VertexConsumer parent, double ox, double oy, double oz) {
            this.parent = parent;
            this.ox = ox;
            this.oy = oy;
            this.oz = oz;
        }

        @Override
        public VertexConsumer vertex(double x, double y, double z) {
            this.parent.vertex(x + this.ox, y + this.oy, z + this.oz);
            return this;
        }

        @Override
        public VertexConsumer color(int r, int g, int b, int a) {
            this.parent.color(r, g, b, a);
            return this;
        }

        @Override
        public VertexConsumer uv(float u, float v) {
            this.parent.uv(u, v);
            return this;
        }

        @Override
        public VertexConsumer overlayCoords(int u, int v) {
            this.parent.overlayCoords(u, v);
            return this;
        }

        @Override
        public VertexConsumer uv2(int u, int v) {
            this.parent.uv2(u, v);
            return this;
        }

        @Override
        public VertexConsumer normal(float x, float y, float z) {
            this.parent.normal(x, y, z);
            return this;
        }

        @Override
        public void endVertex() {
            this.parent.endVertex();
        }

        @Override
        public void defaultColor(int r, int g, int b, int a) {
            this.parent.defaultColor(r, g, b, a);
        }

        @Override
        public void unsetDefaultColor() {
            this.parent.unsetDefaultColor();
        }
    }
}
