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
import jp.ngt.ngtlib.math.Vec3;
import jp.ngt.rtm.modelpack.IResourceSelector;
import jp.ngt.rtm.modelpack.ResourceType;
import jp.ngt.rtm.modelpack.ScriptExecuter;
import jp.ngt.rtm.modelpack.modelset.ModelSetMachine;
import jp.ngt.rtm.modelpack.state.ResourceState;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

@SuppressWarnings({"rawtypes", "unchecked"})
public abstract class TileEntityMachineBase extends TileEntityPlaceable implements IResourceSelector, ITickableTileEntity, tw.com.c_trec.rtmr.ngtlib.block.LegacyLight.ILightValueTile {
    private ResourceState<ModelSetMachine> state = new ResourceState<>(this.getSubType(), this);
    private ScriptExecuter executer = new ScriptExecuter();
    private float pitch;
    public int tick;
    public boolean isGettingPower;
    protected Vec3 normal;
    /**
     * メタで保存してた方向データを更新したか
     */
    private boolean yawFixed;

    public TileEntityMachineBase(BlockEntityType<?> type, BlockPos pos, BlockState blockState) {
        super(type, pos, blockState);
    }

    @Override
    public void readFromNBT(CompoundTag nbt) {
        jp.apple.appleextended.compat.ReplaySyncManager.patchResourceSelectorMetadata(this, nbt);
        super.readFromNBT(nbt);
        this.state.readFromNBT(nbt.getCompound("State"));
        this.pitch = nbt.getFloat("Pitch");
        this.yawFixed = nbt.contains("Yaw");
    }

    @Override
    public CompoundTag writeToNBT(CompoundTag nbt) {
        super.writeToNBT(nbt);
        nbt.put("State", this.state.writeToNBT());
        nbt.putFloat("Pitch", this.pitch);
        return nbt;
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
    public void setRotation(float par1, boolean synch) {
        super.setRotation(par1, synch);
        this.yawFixed = true;
    }

    /**
     * 1.12 BlockMachineBase#getLightValue (see tw.com.c_trec.rtmr.ngtlib.block.LegacyLight)
     */
    @Override
    public int getLightValue() {
        jp.ngt.rtm.modelpack.cfg.MachineConfig machineconfig = this.getResourceState().getResourceSet().getConfig();
        return this.isGettingPower ? machineconfig.brightness[1] : machineconfig.brightness[0];
    }

    /**
     * 1.7.10 / KaizPatchX script API (K TileEntityMachineBase.java:76). The block light follows on the server through
     * LegacyLight#sync after the tile entity update.
     * KaizPatchX behavior (user decision 2026-11-11): script-callable alias
     */
    public void setGettingPower(boolean par1) {
        if (this.isGettingPower != par1) {
            this.isGettingPower = par1;
            this.markDirty();
            if (this.level != null) {
                BlockUtil.markBlockForUpdate(this.getWorld(), this.getPos());
            }
        }
    }

    public float getPitch() {
        return this.pitch;
    }

    public Vec3 getNormal(float x, float y, float z, float pitch, float yaw) {
        if (this.normal == null) {
            this.normal = new Vec3(x, y, z);
        }
        return this.normal;
    }

    /**
     * 右クリック時
     */
    public void onActivate() {
        ModelSetMachine set = this.getResourceState().getResourceSet();
        if (this.level.isClientSide && set.getConfig().sound_OnActivate != null) {
            jp.ngt.rtm.RTMCore.proxy.playSound(this, set.getConfig().sound_OnActivate, 1.0F, 1.0F);
        }
    }

    @Override
    public boolean shouldRenderInPass(int pass) {
        return pass >= 0;
    }

    @Environment(EnvType.CLIENT)
    @Override
    public AABB getRenderBoundingBox() {
        AABB bb = new AABB(this.getPos());
        return bb.move(getOffsetX(), getOffsetY(), getOffsetZ());
    }

    @Override
    public ResourceState<ModelSetMachine> getResourceState() {
        return this.state;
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
    public int[] getSelectorPos() {
        return new int[]{this.getPos().getX(), this.getPos().getY(), this.getPos().getZ()};
    }

    @Override
    public boolean closeGui(ResourceState par1) {
        return true;
    }

    public abstract ResourceType getSubType();

    @Override
    public void fillCrashReportCategory(net.minecraft.CrashReportCategory reportCategory) {
        super.fillCrashReportCategory(reportCategory);
        com.anatawa12.fixRtm.rtm.block.tileentity.TileEntityMachineBaseKt.addInfoToCrashReport(this, reportCategory);
    }

    @Override
    public float getRotationX() {
        return super.getRotationX();
    }

    @Override
    public void setRotationXYZS(float x, float y, float z, float s, boolean sync) {
        super.setRotationXYZS(x, y, z, s, sync);
        this.pitch = x;
    }

    @Override
    public void setRotation(Player player, float rotationInterval, boolean synch) {
        super.setRotation(player, rotationInterval, synch);
        this.pitch = 0.0F;
    }
}
