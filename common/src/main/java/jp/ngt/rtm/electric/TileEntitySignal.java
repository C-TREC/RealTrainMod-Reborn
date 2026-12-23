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

import com.anatawa12.fixRtm.rtm.electric.TileEntitySignalKt;
import jp.ngt.ngtlib.block.BlockUtil;
import tw.com.c_trec.rtmr.ngtlib.block.ITickableTileEntity;
import jp.ngt.ngtlib.block.TileEntityCustom;
import jp.ngt.ngtlib.block.TileEntityPlaceable;
import jp.ngt.ngtlib.util.NGTRegHandler;
import jp.ngt.rtm.RTMResource;
import jp.ngt.rtm.modelpack.IResourceSelector;
import jp.ngt.rtm.modelpack.ScriptExecuter;
import jp.ngt.rtm.modelpack.modelset.ModelSetSignal;
import jp.ngt.rtm.modelpack.state.ResourceState;
import jp.ngt.rtm.modelpack.state.ResourceStateWithBlock;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.CrashReportCategory;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.AABB;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

@SuppressWarnings("rawtypes")
public class TileEntitySignal extends TileEntityPlaceable implements IProvideElectricity, IResourceSelector, ITickableTileEntity, jp.ngt.rtm.modelpack.DataFormProvider {
    private ResourceStateWithBlock<ModelSetSignal> state = new ResourceStateWithBlock<>(RTMResource.SIGNAL, this);
    private ScriptExecuter executer = new ScriptExecuter();

    private BlockEntity origTileEntity;
    /**
     * the exact 1.20 state of the replaced block (NBT "BaseBlockState", not in 1.12). Skull rotation and banner
     * colour were tile entity data in 1.12 but are block state properties now, so the 1.12 name + meta of the resource
     * state cannot restore them; null for signals from 1.12 worlds (name + meta used, as before).
     */
    private BlockState origBlockState;
    public int blockDirection;
    private int signalLevel = 0;
    public int tick;

    public TileEntitySignal(BlockPos pos, BlockState blockState) {
        super(NGTRegHandler.getTileEntityType(TileEntitySignal.class), pos, blockState);
        this.state.setBlock(Blocks.AIR, 0);
    }

    // add-on API tw.com.c_trec.rtmr.api.rail.LoadedRailBlocks (server levels)
    @Override
    public void clearRemoved() {
        super.clearRemoved();
        tw.com.c_trec.rtmr.api.rail.LoadedRailBlocks.joined(this);
    }

    @Override
    public void setRemoved() {
        super.setRemoved();
        tw.com.c_trec.rtmr.api.rail.LoadedRailBlocks.left(this);
    }

    @Override
    public void readFromNBT(CompoundTag nbt) {
        jp.apple.appleextended.compat.ReplaySyncManager.patchResourceSelectorMetadata(this, nbt);
        super.readFromNBT(nbt);
        this.state.readFromNBT(nbt.getCompound("State"));
        this.blockDirection = nbt.getInt("blockDir");
        this.signalLevel = nbt.getInt("Signal");

        if (this.level != null && this.level.isClientSide) {
            BlockUtil.markBlockForUpdate(this.getWorld(), this.getPos());//描画の更新
        }

        this.origBlockState = nbt.contains("BaseBlockState", net.minecraft.nbt.Tag.TAG_COMPOUND)
                ? net.minecraft.nbt.NbtUtils.readBlockState(net.minecraft.core.registries.BuiltInRegistries.BLOCK.asLookup(), nbt.getCompound("BaseBlockState")) : null;
        if (this.origBlockState != null && this.origBlockState.isAir()) this.origBlockState = null;
        if (nbt.contains("BaseBlockData")) {
            // 1.12 TileEntity.create(null, nbt): 1.20 needs the state of the original block (kept in the resource state)
            this.origTileEntity = BlockEntity.loadStatic(this.getPos(), this.getOrigBlockState(), nbt.getCompound("BaseBlockData"));
        }
    }

    @Override
    public CompoundTag writeToNBT(CompoundTag nbt) {
        super.writeToNBT(nbt);
        nbt.put("State", this.state.writeToNBT());
        nbt.putInt("blockDir", this.blockDirection);
        nbt.putInt("Signal", this.signalLevel);

        if (this.origBlockState != null) {
            nbt.put("BaseBlockState", net.minecraft.nbt.NbtUtils.writeBlockState(this.origBlockState));
        }
        if (this.origTileEntity != null) {
            nbt.put("BaseBlockData", saveTile(this.origTileEntity));
        }

        return nbt;
    }

    private static CompoundTag saveTile(BlockEntity tile) {
        return tile instanceof TileEntityCustom ? ((TileEntityCustom) tile).writeToNBT(new CompoundTag()) : tile.saveWithFullMetadata();
    }

    @Override
    public void update() {
        ++this.tick;
        if (this.tick == Integer.MAX_VALUE) {
            this.tick = 0;
        }
        if (this.getWorld().isClientSide) {
            jp.apple.appleextended.compat.ReplaySyncManager.checkModelSync(this);
        }
        if (!this.getWorld().isClientSide) {
            this.executer.execScript(this);
        }
    }

    @Override
    public int getElectricity() {
        return 0;
    }

    @Override
    public void setElectricity(int x, int y, int z, int level) {
        if (!this.level.isClientSide) {
            ModelSetSignal modelSet = this.getResourceState().getResourceSet();
            if (level > modelSet.getConfig().maxSignalLevel) {
                level = modelSet.getConfig().maxSignalLevel;
            }
            this.signalLevel = level;
            this.markDirty();
            this.sendPacket();
        }
    }

    public void setSignalProperty(String name, Block par1, int par2, Player player, BlockEntity tile) {
        this.state.setResourceName(name);
        this.state.setBlock(par1, this.getBlockMetadata());
        this.origTileEntity = tile;
        this.blockDirection = par2;
        this.setRotation(player, 15.0F, false);
        this.sendPacket();
        this.markDirty();
    }

    public BlockEntity getOrigTileEntity() {
        return this.origTileEntity;
    }

    /** keeps the exact state of the replaced block (see {@link #origBlockState}) */
    public void setOrigBlockState(BlockState state) {
        this.origBlockState = state;
    }

    /** the replaced block's state: exact when known, else from the 1.12 name + meta */
    public BlockState getOrigBlockState() {
        BlockState s = this.origBlockState;
        return s != null && s.getBlock() == this.state.getBlockState().getBlock() ? s : this.state.getBlockState();
    }

    @Environment(EnvType.CLIENT)
    public float getBlockDirection() {
        return (float) this.blockDirection * 90.0F;
    }

    @Environment(EnvType.CLIENT)
    public int getSignal() {
        return this.signalLevel;
    }

    @Environment(EnvType.CLIENT)
    public void setSignal(int par1) {
        this.signalLevel = par1;
    }

    public Block getRenderBlock() {
        return this.getResourceState().block;
    }

    public void setOrigBlock() {
        Block block = this.getRenderBlock();
        int meta = BlockUtil.getMetadata(this.getWorld(), this.getPos());
        BlockState exact = this.origBlockState;
        if (exact != null && exact.getBlock() == block) {
            this.getWorld().setBlock(this.getPos(), exact, 3);
        } else {
            BlockUtil.setBlock(this.getWorld(), this.getPos(), block, meta, 3);
        }

        BlockEntity tile = this.getWorld().getBlockEntity(this.getPos());
        if (this.origTileEntity != null && tile != null) {
            tile.load(saveTile(this.origTileEntity));
        }
    }

    @Override
    public boolean shouldRenderInPass(int pass) {
        return pass >= 0;
    }

    @Override
    @Environment(EnvType.CLIENT)
    public AABB getRenderBoundingBox() {
        double i = this.getPos().getX() + this.getOffsetX();
        double j = this.getPos().getY() + this.getOffsetY();
        double k = this.getPos().getZ() + this.getOffsetZ();
        return new AABB((double) i, (double) j, (double) k, (double) (i + 1), (double) (j + 2), (double) (k + 1))
                .minmax(new AABB(this.getPos()));
    }

    @Override
    public ResourceStateWithBlock<ModelSetSignal> getResourceState() {
        return this.state;
    }

    @Override
    public void updateResourceState() {
        if (this.level == null || !this.level.isClientSide) {
            this.markDirty();
            this.sendPacket();
        }
    }

    @Override
    public int[] getSelectorPos() {
        return new int[]{this.getPos().getX(), this.getPos().getY(), this.getPos().getZ()};
    }

    @Override
    public boolean closeGui(ResourceState par1) {
        return true;
    }

    // KaizPatchX TileEntitySignal implements DataFormProvider
    @Override
    public jp.ngt.rtm.modelpack.cfg.DataFormConfig getDataFormConfig() {
        return this.getResourceState().getResourceSet().getConfig().customForm;
    }

    @Override
    public String getDataFormPermission() {
        return jp.ngt.rtm.RTMCore.CHANGE_MODEL;
    }

    @Override
    public void fillCrashReportCategory(CrashReportCategory reportCategory) {
        super.fillCrashReportCategory(reportCategory);
        TileEntitySignalKt.addInfoToCrashReport(this, reportCategory);
    }
}
