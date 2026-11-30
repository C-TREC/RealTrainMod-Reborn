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

package jp.ngt.rtm.entity.train.parts;

import com.anatawa12.fixRtm.rtm.entity.train.parts.EntityCargoWithModelKt;
import jp.ngt.ngtlib.network.PacketNBT;
import jp.ngt.rtm.RTMCore;
import jp.ngt.rtm.RTMItem;
import jp.ngt.rtm.entity.vehicle.EntityVehicleBase;
import jp.ngt.rtm.item.ItemWithModel;
import jp.ngt.rtm.modelpack.IResourceSelector;
import jp.ngt.rtm.modelpack.ResourceType;
import jp.ngt.rtm.modelpack.modelset.ModelSetBase;
import jp.ngt.rtm.modelpack.state.ResourceState;
import net.minecraft.CrashReportCategory;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

@SuppressWarnings({"rawtypes", "unchecked"})
public abstract class EntityCargoWithModel<T extends ModelSetBase> extends EntityCargo implements IResourceSelector<T> {
    /** AppleExtended ReplaySyncManager SYNC_MODEL_CARGO (registered only with ReplayMod), see ReplaySyncManager */
    public static final net.minecraft.network.syncher.EntityDataAccessor<String> REPLAY_SYNC_MODEL =
            net.minecraft.network.syncher.SynchedEntityData.defineId(EntityCargoWithModel.class, net.minecraft.network.syncher.EntityDataSerializers.STRING);
    private final ResourceState<T> state = new ResourceState<>(this.getSubType(), this);

    public EntityCargoWithModel(EntityType<?> type, Level par1) {
        super(type, par1);
    }

    public EntityCargoWithModel(EntityType<?> type, Level par1, ItemStack itemStack, int x, int y, int z) {
        super(type, par1, itemStack, x, y, z);
    }

    public EntityCargoWithModel(EntityType<?> type, Level par1, EntityVehicleBase par2, ItemStack par3, float[] par4Pos, byte id) {
        super(type, par1, par2, par3, par4Pos, id);
    }

    @Override
    protected void defineSynchedData() {
        jp.apple.appleextended.compat.ReplaySyncManager.registerData(this);
        super.defineSynchedData();
    }

    @Override
    public void syncData() {
        this.updateResourceState();
    }

    @Override
    protected void readCargoFromNBT(CompoundTag nbt) {
        this.state.readFromNBT(nbt.getCompound("State"));
    }

    @Override
    protected void writeCargoToNBT(CompoundTag nbt) {
        nbt.put("State", this.state.writeToNBT());
    }

    @Override
    public boolean processInitialInteract(Player player, InteractionHand hand) {
        if (player.isShiftKeyDown()) {
            if (this.level().isClientSide) {
                tw.com.c_trec.rtmr.compat.gui.LegacyGuiHandler.openGui(player, RTMCore.MODID, RTMCore.guiIdSelectEntityModel, player.level(), this.getId(), 0, 0);
            }
            return true;
        }
        return false;
    }

    @Override
    public void onUpdate() {
        super.onUpdate();
        jp.apple.appleextended.compat.ReplaySyncManager.syncModel(this, false);
    }

    @Override
    public ResourceState<T> getResourceState() {
        return this.state;
    }

    @Override
    public void updateResourceState() {
        if (this.level() == null || !this.level().isClientSide) {
            this.writeCargoToItem();
            PacketNBT.sendToClient(this);

            jp.apple.appleextended.compat.ReplaySyncManager.syncModel(this, true);

            if (this.getParentVehicle() != null) {
                this.updatePartPos(this.getParentVehicle());
            }
        }
    }

    @Override
    public int[] getSelectorPos() {
        return new int[]{this.getId(), jp.ngt.rtm.network.PacketSelectResource.ENTITY_Y, 0}; // port: was -1
    }

    @Override
    public boolean closeGui(ResourceState par1) {
        this.updateResourceState();
        return true;
    }

    protected abstract ResourceType getSubType();

    @Override
    public void fillCrashReportCategory(CrashReportCategory category) {
        super.fillCrashReportCategory(category);
        EntityCargoWithModelKt.addEntityCrashInfo(this, category);
    }

    /** 1.12 getPickedResult(target): the cargo item with this model */
    @Override
    public ItemStack getPickResult() {
        ItemStack itemStack = this.getItem();
        ((ItemWithModel) RTMItem.itemCargo).setModelState(itemStack, this.getResourceState());
        return itemStack;
    }

    protected abstract ItemStack getItem();
}
