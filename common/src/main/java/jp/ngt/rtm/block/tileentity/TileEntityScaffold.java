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

package jp.ngt.rtm.block.tileentity;

import jp.ngt.ngtlib.math.PooledVec3;
import jp.ngt.ngtlib.math.Vec3;
import jp.ngt.ngtlib.util.NGTRegHandler;
import jp.ngt.rtm.RTMResource;
import jp.ngt.rtm.modelpack.ResourceType;
import jp.ngt.rtm.modelpack.cfg.ModelConfig;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

@SuppressWarnings("rawtypes")
public class TileEntityScaffold extends TileEntityOrnament {
    private byte dir;

    public TileEntityScaffold(BlockPos pos, BlockState state) {
        this(NGTRegHandler.getTileEntityType(TileEntityScaffold.class), pos, state);
    }

    protected TileEntityScaffold(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    @Override
    public void readFromNBT(CompoundTag nbt) {
        super.readFromNBT(nbt);
        this.dir = nbt.getByte("direction");
    }

    @Override
    public CompoundTag writeToNBT(CompoundTag nbt) {
        super.writeToNBT(nbt);
        nbt.putByte("direction", this.dir);
        return nbt;
    }

    public byte getDir() {
        return this.dir;
    }

    public void setDir(byte par1) {
        this.dir = par1;
        this.sendPacket();
    }

    public Vec3 getMotionVec() {
        float speed = this.getResourceState().getResourceSet().getConfig().conveyorSpeed;
        if (speed != 0.0F) {
            Vec3 vec = this.getVec(speed);
            vec = vec.rotateAroundY(180.0F - (this.getDir() * 90.0F));
            return vec;
        }
        return Vec3.ZERO;
    }

    protected Vec3 getVec(float par1) {
        return PooledVec3.create(0.0F, 0.0F, par1);
    }

    @Override
    @Environment(EnvType.CLIENT)
    public AABB getRenderBoundingBox() {
        ModelConfig cfg = this.getResourceState().getResourceSet().getConfig();
        float[] fa = cfg.renderAABB;
        BlockPos pos = this.getPos();
        return new AABB(
                pos.getX() + fa[0],
                pos.getY() + fa[1],
                pos.getZ() + fa[2],
                pos.getX() + fa[3],
                pos.getY() + fa[4],
                pos.getZ() + fa[5]);
    }

    @Override
    protected ResourceType getSubType() {
        return RTMResource.ORNAMENT_SCAFFOLD;
    }
}
