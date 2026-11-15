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
import jp.ngt.ngtlib.block.TileEntityCustom;
import jp.ngt.ngtlib.util.NGTRegHandler;
import jp.ngt.rtm.compat.legacy.ForgeEntityData;
import jp.ngt.rtm.entity.train.EntityTrainBase;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

import java.util.List;

/**
 * port: TileEntityCustom gives the 1.12 overrides of this class (update tag / packet = the full writeToNBT, the client
 * applies it with readFromNBT). The 1.12 base TileEntity wrote / read id, x, y, z, which TileEntityCustom does too.
 */
public class TileEntitySounder extends TileEntityCustom implements ITickableTileEntity {
    private String selectedSound = "minecraft:block.note.pling";
    private String selectedSound2 = "minecraft:block.note.pling";
    private boolean useRSIF = false;
    private boolean loop = true;

    public TileEntitySounder(BlockPos pos, BlockState state) {
        super(NGTRegHandler.getTileEntityType(TileEntitySounder.class), pos, state);
    }

    @Override
    public CompoundTag writeToNBT(CompoundTag compound) {
        super.writeToNBT(compound);
        compound.putString("SelectedSound", selectedSound);
        compound.putString("SelectedSound2", selectedSound2);
        compound.putBoolean("UseRSIF", useRSIF);
        compound.putBoolean("Loop", loop);
        return compound;
    }

    @Override
    public void readFromNBT(CompoundTag compound) {
        super.readFromNBT(compound);

        this.selectedSound = compound.getString("SelectedSound");
        this.selectedSound2 = compound.getString("SelectedSound2");
        this.useRSIF = compound.getBoolean("UseRSIF");
        this.loop = compound.getBoolean("Loop");


        if (this.selectedSound.isEmpty())
            this.selectedSound = "minecraft:block.note.pling";
        if (this.selectedSound2.isEmpty())
            this.selectedSound2 = "minecraft:block.note.pling";
    }

    @Override
    public void update() {
        if (!level.isClientSide) {

            String targetSound = selectedSound;
            if (this.useRSIF) {

                // 1.12 World#isBlockPowered = 1.20 hasNeighborSignal
                targetSound = level.hasNeighborSignal(worldPosition) ? selectedSound : selectedSound2;
            }

            BlockPos pos = this.worldPosition;
            AABB aabb = new AABB(pos.getX() - 3, pos.getY() - 3, pos.getZ() - 3,
                    pos.getX() + 4, pos.getY() + 4, pos.getZ() + 4);
            List<Entity> entities = level.getEntitiesOfClass(Entity.class, aabb);

            for (Entity entity : entities) {
                if (entity instanceof EntityTrainBase) {
                    EntityTrainBase train = (EntityTrainBase) entity;
                    String currentSound = ForgeEntityData.get(train).getString("arse_sound");

                    if (!currentSound.equals(targetSound)) {
                        ARSE.network.sendToAll(new PacketArsePlaySound(train, targetSound, loop));
                        ForgeEntityData.get(train).putString("arse_sound", targetSound);
                        ForgeEntityData.get(train).putBoolean("arse_loop", loop);
                        train.hurtMarked = true; // 1.12 velocityChanged
                    }
                }
            }
        }
    }

    public String getSelectedSound() {
        return selectedSound;
    }

    public void setSelectedSound(String sound) {
        this.selectedSound = sound;
        this.markDirty();
        this.sync();
    }

    public boolean isLoop() {
        return loop;
    }

    public void setLoop(boolean loop) {
        this.loop = loop;
        this.markDirty();
        this.sync();
    }

    public String getSelectedSound2() {
        return selectedSound2;
    }

    public void setSelectedSound2(String sound) {
        this.selectedSound2 = sound;
        markDirty();
        sync();
    }

    public boolean isUseRSIF() {
        return useRSIF;
    }

    public void setUseRSIF(boolean use) {
        this.useRSIF = use;
        markDirty();
        sync();
    }

    private void sync() {
        if (this.level != null) {
            BlockState state = this.level.getBlockState(this.worldPosition);
            this.level.sendBlockUpdated(this.worldPosition, state, state, 3);
        }
    }
}
