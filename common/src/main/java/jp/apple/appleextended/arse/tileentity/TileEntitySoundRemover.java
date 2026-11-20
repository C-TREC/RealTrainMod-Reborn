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

package jp.apple.appleextended.arse.tileentity;

import jp.apple.appleextended.arse.core.ARSE;
import jp.apple.appleextended.arse.network.PacketArsePlaySound;
import jp.ngt.ngtlib.block.ITickableTileEntity;
import jp.ngt.ngtlib.util.NGTRegHandler;
import jp.ngt.rtm.compat.legacy.ForgeEntityData;
import jp.ngt.rtm.entity.train.EntityTrainBase;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

import java.util.List;

/**
 * port: a plain 1.12 TileEntity (no update packet; the update tag had only id / x / y / z, so clients always saw
 * UseRS = false, as with the 1.20 default empty update tag).
 */
public class TileEntitySoundRemover extends BlockEntity implements ITickableTileEntity {
    private boolean useRS = false;

    public TileEntitySoundRemover(BlockPos pos, BlockState state) {
        super(NGTRegHandler.getTileEntityType(TileEntitySoundRemover.class), pos, state);
    }

    @Override
    protected void saveAdditional(CompoundTag compound) {
        super.saveAdditional(compound);
        compound.putBoolean("UseRS", useRS);
    }

    @Override
    public void load(CompoundTag compound) {
        super.load(compound);
        this.useRS = compound.getBoolean("UseRS");
    }

    @Override
    public void update() {
        if (!level.isClientSide) {
            if (this.useRS && !level.hasNeighborSignal(worldPosition)) {
                return;
            }
            BlockPos pos = this.worldPosition;
            AABB aabb = new AABB(pos.getX() - 3, pos.getY() - 3, pos.getZ() - 3,
                    pos.getX() + 4, pos.getY() + 4, pos.getZ() + 4);
            List<Entity> entities = level.getEntitiesOfClass(Entity.class, aabb);

            for (Entity entity : entities) {
                if (entity instanceof EntityTrainBase) {
                    EntityTrainBase train = (EntityTrainBase) entity;
                    String currentSound = ForgeEntityData.get(train).getString("arse_sound");

                    if (!currentSound.equals("none")) {
                        ForgeEntityData.get(train).putString("arse_sound", "none");
                        ForgeEntityData.get(train).putBoolean("arse_loop", false);

                        train.hurtMarked = true; // 1.12 velocityChanged

                        ARSE.network.sendToAll(
                                new PacketArsePlaySound(train, "none", false));

                        System.out.println("[ARSE] Force Stopped: " + train.getId());
                    }
                }
            }
        }
    }

    public boolean isUseRS() {
        return useRS;
    }

    public void setUseRS(boolean useRS) {
        this.useRS = useRS;
        this.setChanged();

        if (this.level != null) {
            BlockState state = this.level.getBlockState(this.worldPosition);
            this.level.sendBlockUpdated(this.worldPosition, state, state, 3);
        }
    }
}
