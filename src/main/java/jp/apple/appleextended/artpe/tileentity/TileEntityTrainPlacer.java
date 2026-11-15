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

package jp.apple.appleextended.artpe.tileentity;

import jp.ngt.ngtlib.util.NGTRegHandler;
import jp.ngt.rtm.RTMResource;
import jp.ngt.rtm.modelpack.IResourceSelector;
import jp.ngt.rtm.modelpack.ResourceType;
import jp.ngt.rtm.modelpack.state.ResourceState;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.IntTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * A plain 1.12 TileEntity: no update packet, and the update tag (chunk data) is the 1.12 base
 * {@code writeInternal} = id / x / y / z only, which the client reads with readFromNBT (an empty model list becomes
 * one empty slot). The list the GUI edits is the client's copy; the server's copy is only what was saved.
 */
@SuppressWarnings({"rawtypes", "unchecked"})
public class TileEntityTrainPlacer extends BlockEntity implements IResourceSelector {
    public final List<String> trainModels = new ArrayList<>();
    public final List<Integer> trainDirs = new ArrayList<>();
    public int editingIndex = 0;

    public TileEntityTrainPlacer(BlockPos pos, BlockState state) {
        super(NGTRegHandler.getTileEntityType(TileEntityTrainPlacer.class), pos, state);
    }

    @Override
    public ResourceState getResourceState() {
        String modelName = (editingIndex < trainModels.size()) ? trainModels.get(editingIndex) : "";
        ResourceType type = getTrainResourceType(modelName);
        ResourceState state = new ResourceState(type, this);
        state.setResourceName(modelName != null ? modelName : "");
        return state;
    }

    private ResourceType getTrainResourceType(String modelName) {
        if (modelName == null || modelName.isEmpty()) return RTMResource.TRAIN_EC;
        String lower = modelName.toLowerCase();
        if (lower.contains("ec_") || lower.matches(".*\\bec\\b.*")) return RTMResource.TRAIN_EC;
        if (lower.contains("dc_") || lower.matches(".*\\bdc\\b.*")) return RTMResource.TRAIN_DC;
        if (lower.contains("cc_") || lower.matches(".*\\bcc\\b.*")) return RTMResource.TRAIN_CC;
        if (lower.contains("tc_") || lower.matches(".*\\btc\\b.*")) return RTMResource.TRAIN_TC;
        if (lower.contains("test")) return RTMResource.TRAIN_TEST;
        return RTMResource.TRAIN_EC;
    }

    @Override
    public void updateResourceState() {
        this.setChanged();
        if (this.level != null) {
            BlockState blockState = level.getBlockState(worldPosition);
            level.sendBlockUpdated(worldPosition, blockState, blockState, 3);
        }
    }

    @Override
    public int[] getSelectorPos() {
        return new int[]{this.worldPosition.getX(), this.worldPosition.getY(), this.worldPosition.getZ()};
    }

    @Environment(EnvType.CLIENT)
    @Override
    public boolean closeGui(ResourceState state) {
        if (state != null) {
            String name = state.getResourceName();
            if (name != null && editingIndex < trainModels.size()) {
                this.trainModels.set(editingIndex, name);
                this.setChanged();
                return true;
            }
        }
        return true;
    }

    public void addEmptySlot() {
        this.trainModels.add("");
        this.trainDirs.add(0);
        this.setChanged();
    }

    /** 1.12 writeToNBT (the base part, id / x / y / z, is the 1.20 saveWithFullMetadata part) */
    @Override
    protected void saveAdditional(CompoundTag compound) {
        super.saveAdditional(compound);
        ListTag modelList = new ListTag();
        for (String model : trainModels) {
            modelList.add(StringTag.valueOf(model != null ? model : ""));
        }
        compound.put("SelectedModels", modelList);

        ListTag dirList = new ListTag();
        for (Integer dir : trainDirs) {
            dirList.add(IntTag.valueOf(dir));
        }
        compound.put("SelectedDirs", dirList);
    }

    /** 1.12 readFromNBT */
    @Override
    public void load(CompoundTag compound) {
        super.load(compound);
        trainModels.clear();
        ListTag modelList = compound.getList("SelectedModels", Tag.TAG_STRING);
        for (int i = 0; i < modelList.size(); i++) {
            trainModels.add(modelList.getString(i));
        }

        trainDirs.clear();
        ListTag dirList = compound.getList("SelectedDirs", Tag.TAG_INT);
        for (int i = 0; i < dirList.size(); i++) {
            trainDirs.add(((IntTag) dirList.get(i)).getAsInt());
        }

        if (trainModels.isEmpty()) {
            trainModels.add("");
            trainDirs.add(0);
        }

        while (trainDirs.size() < trainModels.size()) trainDirs.add(0);
    }

    /** 1.12 TileEntity#getUpdatePacket default: null (block updates do not resend this tile entity) */
    @Nullable
    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return null;
    }

    /** 1.12 TileEntity#getUpdateTag default: writeInternal (id, x, y, z) */
    @Override
    public CompoundTag getUpdateTag() {
        CompoundTag tag = new CompoundTag();
        ResourceLocation id = BlockEntityType.getKey(this.getType());
        if (id != null) {
            tag.putString("id", id.toString());
        }
        tag.putInt("x", this.worldPosition.getX());
        tag.putInt("y", this.worldPosition.getY());
        tag.putInt("z", this.worldPosition.getZ());
        return tag;
    }
}
