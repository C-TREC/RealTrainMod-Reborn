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

package jp.ngt.rtm.electric;

import jp.ngt.ngtlib.math.Vec3;
import jp.ngt.rtm.entity.EntityElectricalWiring;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.Blocks;

/**
 * The wiring "tile entity" of a wiring entity (ATC, train detector). It is never placed in the world (as in 1.12).
 * <p>
 * port: 1.20 block entity positions are final, the 1.12 code moved this one to the entity's block
 * ({@code setPos}, and {@code readFromNBT} read x/y/z), so the position is kept in {@link #pos}. The 1.20 base needs
 * a block entity type: the insulator one (never used: this tile is not placed nor saved by type; 1.20 does not
 * allow unregistered block entity types).
 */
public class TileEntityDummyEW extends TileEntityElectricalWiring {
    public final EntityElectricalWiring entityEW;
    private int prevSignal;
    private BlockPos pos = BlockPos.ZERO;

    public TileEntityDummyEW(EntityElectricalWiring par1Entity) {
        super(jp.ngt.ngtlib.util.NGTRegHandler.getTileEntityType(TileEntityInsulator.class), BlockPos.ZERO, Blocks.AIR.defaultBlockState());
        this.entityEW = par1Entity;
    }

    @Override
    public BlockPos getBlockPos() {
        return this.pos;
    }

    /**
     * 1.12 TileEntity#setPos
     */
    public void setPos(BlockPos pos) {
        this.pos = pos.immutable();
    }

    @Override
    public void readFromNBT(CompoundTag nbt) {
        // 1.12 TileEntity#readFromNBT read the position
        this.pos = new BlockPos(nbt.getInt("x"), nbt.getInt("y"), nbt.getInt("z"));
        super.readFromNBT(nbt);
    }

    @Override
    public void markDirty() {
        // 1.12 TileEntity#markDirty: World#markChunkDirty(pos) (block type air: no comparator update)
        if (this.level != null) {
            this.level.blockEntityChanged(this.pos);
        }
    }

    @Override
    public void onGetElectricity(int x, int y, int z, int level, int counter) {
        super.onGetElectricity(x, y, z, level, counter);

        if (!(x == this.getX() && y == this.getY() && z == this.getZ())) {
            this.entityEW.setElectricity(level);
        }
    }

    @Override
    public void update() {
        super.update();

        if (!this.level.isClientSide) {
            int level = this.entityEW.getElectricity();
            if (level >= 0 && level != this.prevSignal) {
                this.onGetElectricity(this.getX(), this.getY(), this.getZ(), level, 0);
                this.prevSignal = level;
            }
        }
    }

    @Override
    public boolean isBlockTile() {
        return false;
    }

    @Override
    public Vec3 getWirePos() {
        return new Vec3(0.0, -0.5, 0.0);
    }
}
