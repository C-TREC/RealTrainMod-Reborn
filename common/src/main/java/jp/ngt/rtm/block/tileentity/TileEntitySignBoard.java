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

import jp.ngt.ngtlib.block.BlockUtil;
import tw.com.c_trec.rtmr.ngtlib.block.ITickableTileEntity;
import jp.ngt.ngtlib.block.TileEntityPlaceable;
import jp.ngt.ngtlib.util.NGTRegHandler;
import jp.ngt.rtm.RTMResource;
import jp.ngt.rtm.modelpack.IResourceSelector;
import jp.ngt.rtm.modelpack.cfg.SignboardConfig;
import jp.ngt.rtm.modelpack.modelset.TextureSetSignboard;
import jp.ngt.rtm.modelpack.state.ResourceState;
import jp.ngt.rtm.modelpack.state.ResourceStateSignboard;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

@SuppressWarnings("rawtypes")
public class TileEntitySignBoard extends TileEntityPlaceable implements IResourceSelector, ITickableTileEntity, tw.com.c_trec.rtmr.ngtlib.block.LegacyLight.ILightValueTile {
    private ResourceStateSignboard state = new ResourceStateSignboard(RTMResource.SIGNBOARD, this);
    public boolean isGettingPower;
    private byte direction;
    /** client only (1.12 @SideOnly field; kept on both sides here) */
    public int counter;

    public TileEntitySignBoard(BlockPos pos, BlockState blockState) {
        super(NGTRegHandler.getTileEntityType(TileEntitySignBoard.class), pos, blockState);
    }

    @Override
    public void readFromNBT(CompoundTag nbt) {
        super.readFromNBT(nbt);
        this.state.readFromNBT(nbt.getCompound("State"));
        if (this.state.version < 1) {
            this.getResourceState().setResourceName(nbt.getString("name"));
        }
        this.direction = nbt.getByte("dir");
    }

    @Override
    public CompoundTag writeToNBT(CompoundTag nbt) {
        super.writeToNBT(nbt);
        nbt.put("State", this.state.writeToNBT());
        nbt.putByte("dir", this.direction);
        return nbt;
    }

    @Override
    public void update() {
        TextureSetSignboard set = this.getResourceState().getResourceSet();
        if (this.level.isClientSide) {
            ++this.counter;
            if (this.counter >= set.getConfig().frame * set.getConfig().animationCycle) {
                this.counter = 0;
            }
        }

        boolean b = this.level.getBestNeighborSignal(this.getPos()) > 0;
        // 1.12 relights (every tick for the random light -16); the value is the light state property synced after
        // this update (getLightValue, tw.com.c_trec.rtmr.ngtlib.block.LegacyLight)
        if (this.isGettingPower ^ b) {
            this.isGettingPower = b;
            this.level.getChunkSource().getLightEngine().checkBlock(this.getPos());
        } else if (set.getConfig().lightValue == -16) {
            this.level.getChunkSource().getLightEngine().checkBlock(this.getPos());
        }
    }

    /**
     * 1.12 BlockSignBoard#getLightValue (see tw.com.c_trec.rtmr.ngtlib.block.LegacyLight). port: the random light (-16) is drawn
     * once per server tick (1.12 relit it every tick on each side separately).
     */
    @Override
    public int getLightValue() {
        int value = this.getResourceState().getResourceSet().getConfig().lightValue;
        if (value >= 0) {
            return value;
        } else if (value == -16) {
            return jp.ngt.ngtlib.math.NGTMath.RANDOM.nextInt(6) * 3;
        } else if (this.isGettingPower) {
            return -value;
        }
        return 0;
    }

    @Override
    public void updateResourceState() {
        if (this.level == null || !this.level.isClientSide) {
            this.markDirty();
            this.sendPacket();
            if (this.level != null) {
                BlockUtil.markBlockForUpdate(this.getWorld(), this.getPos());
            }
        } else {
            this.counter = 0;
        }
    }

    @Override
    public int[] getSelectorPos() {
        return new int[]{this.getPos().getX(), this.getPos().getY(), this.getPos().getZ()};
    }

    public byte getDirection() {
        return this.direction;
    }

    public void setDirection(byte par1) {
        this.direction = par1;
        this.sendPacket();
    }

    @Override
    @Environment(EnvType.CLIENT)
    public AABB getRenderBoundingBox() {
        TextureSetSignboard set = this.getResourceState().getResourceSet();
        SignboardConfig cfg = set.getConfig();
        int x = this.getPos().getX();
        int y = this.getPos().getY();
        int z = this.getPos().getZ();
        double height = cfg.height / 2.0F;
        double width = cfg.width / 2.0F;
        double depth = cfg.depth / 2.0F;
        double d0 = width >= depth ? width : depth;
        return new AABB((double) x - d0, (double) y - height, (double) z - d0, (double) x + d0 + 1.0D, (double) y + height + 1.0D, (double) z + d0 + 1.0D);
    }

    @Override
    public ResourceStateSignboard getResourceState() {
        return this.state;
    }

    @Override
    public boolean closeGui(ResourceState par1) {
        return true;
    }
}
