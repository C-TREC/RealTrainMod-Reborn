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
import jp.ngt.ngtlib.math.NGTMath;
import jp.ngt.ngtlib.util.NGTRegHandler;
import jp.ngt.ngtlib.util.NGTUtil;
import jp.ngt.rtm.RTMResource;
import jp.ngt.rtm.modelpack.IResourceSelector;
import jp.ngt.rtm.modelpack.modelset.TextureSetFlag;
import jp.ngt.rtm.modelpack.state.ResourceState;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.state.BlockState;

@SuppressWarnings("rawtypes")
public class TileEntityFlag extends TileEntityPlaceable implements IResourceSelector, ITickableTileEntity {
    private ResourceState<TextureSetFlag> state = new ResourceState<>(RTMResource.FLAG, this);
    /** client only (1.12 @SideOnly field; kept on both sides here) */
    public int tick;
    /** client only */
    public float wave;

    public TileEntityFlag(BlockPos pos, BlockState blockState) {
        super(NGTRegHandler.getTileEntityType(TileEntityFlag.class), pos, blockState);
        if (!NGTUtil.isServer()) {
            //上で初期化するとNoSuchFieldError
            this.wave = (float) NGTMath.RANDOM.nextInt(360);
        }
    }

    @Override
    public void readFromNBT(CompoundTag nbt) {
        super.readFromNBT(nbt);
        this.state.readFromNBT(nbt.getCompound("State"));
        if (this.state.version < 1)//互換
        {
            this.getResourceState().setResourceName(nbt.getString("TextureName"));
        }
    }

    @Override
    public CompoundTag writeToNBT(CompoundTag nbt) {
        super.writeToNBT(nbt);
        nbt.put("State", this.state.writeToNBT());
        return nbt;
    }

    @Override
    public void update() {
        if (this.level.isClientSide) {
            this.wave += 10.0F;
            if (this.wave >= 360.0F) {
                this.wave = 0.0F;
            }

            ++this.tick;
            if (this.tick >= 36000) {
                this.tick = 0;
            }
        }
    }

    @Override
    public void updateResourceState() {
        if (this.level == null || !this.level.isClientSide) {
            this.sendPacket();
            this.markDirty();
            if (this.level != null) {
                BlockUtil.markBlockForUpdate(this.getWorld(), this.getPos());
            }
        }
    }

    @Override
    public ResourceState<TextureSetFlag> getResourceState() {
        return this.state;
    }

    @Override
    public int[] getSelectorPos() {
        return new int[]{this.getPos().getX(), this.getPos().getY(), this.getPos().getZ()};
    }

    @Override
    public boolean closeGui(ResourceState par1) {
        return true;
    }
}
