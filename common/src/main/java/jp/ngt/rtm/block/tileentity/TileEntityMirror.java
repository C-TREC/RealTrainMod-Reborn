/*
 *
 *  * AppleExtended
 *  *
 *  * Original code (c) 2020 anatawa12 and other contributors.
 *  * Modifications (c) 2026 Applepie.
 *  *
 *  * This file is part of AppleExtended, which is a derivative work of fixRTM.
 *  * Both are licensed under the GNU Lesser General Public License version 3.
 *  * See LICENSE.txt in the mod root for full license text.
 *
 *
 */

package jp.ngt.rtm.block.tileentity;

import tw.com.c_trec.rtmr.block.tileentity.MirrorWorldRenderer;

import jp.ngt.ngtlib.block.BlockUtil;
import tw.com.c_trec.rtmr.ngtlib.block.ITickableTileEntity;
import jp.ngt.ngtlib.util.NGTRegHandler;
import jp.ngt.rtm.block.BlockMirror;
import jp.ngt.rtm.block.BlockMirror.MirrorType;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

public class TileEntityMirror extends BlockEntity implements ITickableTileEntity {
    public MirrorType mirrorType;
    /**
     * client only. AppleExtended 1.12 had dummy MirrorComponent / MirrorObject and no renderer (mirrors invisible);
     * port (user decision 2026-11-13): KaizPatchX 1.7.10 mirrors with reflections (RenderMirror, MirrorWorldRenderer).
     */
    public MirrorComponent[] mirrors;

    public TileEntityMirror(BlockPos pos, BlockState state) {
        super(NGTRegHandler.getTileEntityType(TileEntityMirror.class), pos, state);
    }

    @Override
    public void update() {
        if (this.level.isClientSide && this.mirrors == null) {
            this.mirrorType = ((BlockMirror) this.getBlockState().getBlock()).mirrorType;
            this.setupMirror();
        }
    }

    private void setupMirror() {
        boolean b = this.mirrorType == MirrorType.Mono_Panel;
        this.mirrors = new MirrorComponent[b ? 1 : 6];
        for (int i = 0; i < this.mirrors.length; ++i) {
            jp.ngt.ngtlib.block.EnumFace face = b ? jp.ngt.ngtlib.block.EnumFace.get(BlockUtil.getMetadata(this.getBlockState())) : jp.ngt.ngtlib.block.EnumFace.get(i);
            this.mirrors[i] = new MirrorComponent(this.getBlockPos().getX(), this.getBlockPos().getY(), this.getBlockPos().getZ(), this.mirrorType, face);
            MirrorObject.add(this.level, this.mirrors[i], face, this.mirrorType);
        }
    }

    /** 1.12 onChunkUnload and invalidate (block broken): 1.20 setRemoved covers both */
    @Override
    public void setRemoved() {
        super.setRemoved();
        this.removeMirror();
    }

    private void removeMirror() {
        if (this.level != null && this.level.isClientSide && this.mirrors != null) {
            for (int i = 0; i < this.mirrors.length; ++i) {
                MirrorObject.remove(this.mirrors[i]);
            }
            this.mirrors = null;
        }
    }

    public int getAlpha() {
        if (this.mirrorType == MirrorType.Hexa_Cube) {
            int meta = BlockUtil.getMetadata(this.getBlockState());
            return (meta << 4) + meta;//*16
        } else {
            return 0xFF;
        }
    }

    /** 1.12 TileEntity#shouldRenderInPass (used by the renderer port) */
    public boolean shouldRenderInPass(int pass) {
        return this.mirrorType == MirrorType.Hexa_Cube ? pass == 1 : pass == 0;
    }

    @Environment(EnvType.CLIENT)
    public double getMaxRenderDistanceSquared() {
        return 4096.0D;
    }

    @Environment(EnvType.CLIENT)
    public AABB getRenderBoundingBox() {
        return new AABB(this.getBlockPos());
    }
}
