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

package jp.ngt.rtm.item;

import tw.com.c_trec.rtmr.item.ItemWithModelClient;

import com.anatawa12.fixRtm.rtm.item.ItemWithModelEx;
import jp.ngt.ngtlib.io.NGTLog;
import jp.ngt.ngtlib.item.ItemArgHolderBase.ItemArgHolder;
import jp.ngt.ngtlib.item.ItemCustom;
import jp.ngt.rtm.modelpack.IResourceSelector;
import jp.ngt.rtm.modelpack.ModelPackManager;
import jp.ngt.rtm.modelpack.ResourceType;
import jp.ngt.rtm.modelpack.cfg.ModelConfig;
import jp.ngt.rtm.modelpack.modelset.ResourceSet;
import jp.ngt.rtm.modelpack.state.ResourceState;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

import java.util.List;

/**
 * Items carrying a model-pack selection. The NBT format is unchanged from 1.12: the selected model is the
 * ResourceState compound in the stack tag under "State" (written with the default model on first access).
 * Subtypes are the 1.12 item damage (ItemUtil.getMetadata).
 */
@SuppressWarnings({"rawtypes", "unchecked"})
public abstract class ItemWithModel<T extends ResourceSet> extends ItemCustom {
    public ItemWithModel() {
        super();
        // AppleExtended ClientIconSetup.apply(this): done for every registered ItemWithModel at client init (ClientIconSetup.applyAll)
    }

    public ItemWithModel(Item.Properties properties) {
        super(properties);
    }

    @Override
    protected InteractionResultHolder<ItemStack> onItemRightClick(ItemArgHolder holder) {
        if (holder.getWorld().isClientSide) {
            if (this.getModelType(holder.getItemStack()) != null) {
                // port: through a client-only class, so the verifier of this common method never loads GUI classes
                ItemWithModelClient.openGui(this, holder);
            } else {
                NGTLog.debug("No Type");
            }
        }
        return holder.success();
    }

    @net.fabricmc.api.Environment(net.fabricmc.api.EnvType.CLIENT)
    protected final tw.com.c_trec.rtmr.compat.gui.GuiScreen newGuiSelectModel(ItemArgHolder holder) {
        return new jp.ngt.rtm.gui.GuiSelectModel(holder.getWorld(), new ResourceSelector(holder));
    }

    @net.fabricmc.api.Environment(net.fabricmc.api.EnvType.CLIENT)
    public abstract tw.com.c_trec.rtmr.compat.gui.GuiScreen newGuiScreen(ItemArgHolder holder);

    @Override
    protected void addInformation(ItemArgHolder holder, List<String> list, TooltipFlag flag) {
        if (ModelPackManager.INSTANCE.modelLoaded) {
            ResourceState resourcestate = this.getModelState(holder.getItemStack());
            if (resourcestate != null) {
                list.add(ChatFormatting.GRAY + resourcestate.getResourceName());
            }
            addMoreInfo(holder.getItemStack(), list);
        }
    }

    protected void addMoreInfo(ItemStack stack, List<String> list) {
        ResourceState<T> state = this.getModelState(stack);
        if (state != null && state.getDataMap().getEntries().size() > 0) {
            list.add(ChatFormatting.DARK_PURPLE + "(+DataMap)");
        }
        if (ItemWithModelEx.hasOffset(stack)) {
            list.add(ChatFormatting.DARK_PURPLE + "(+Offset)");
        }
    }

    protected abstract ResourceType getModelType(ItemStack itemStack);

    public ResourceState<T> getModelState(ItemStack itemStack) {
        ResourceType type = this.getModelType(itemStack);
        if (type != null) {
            ResourceState<T> state = this.getNewState(itemStack, type);
            // 1.12 hasTagCompound(): the 1.20 "Damage" tag holds the 1.12 metadata (no tag in 1.12), so a stack
            // whose tag is only "Damage" (creative-tab items with meta != 0) gets the default state as in 1.12
            // (previously read an empty State: colour 0 -> useCustomColor models drew black)
            CompoundTag tag = itemStack.getTag();
            if (tag != null && !(tag.size() == 1 && tag.contains("Damage"))) {
                state.readFromNBT(tag.getCompound("State"));
            } else {
                state.setResourceName(type.defaultName);
                // 1.12 setTagCompound({State}); the 1.20 "Damage" entry (= 1.12 metadata) is kept
                itemStack.getOrCreateTag().put("State", state.writeToNBT());
            }
            return state;
        }
        return null;
    }

    protected abstract ResourceState<T> getNewState(ItemStack itemStack, ResourceType type);

    public void setModelState(ItemStack itemStack, ResourceState<T> state) {
        itemStack.getOrCreateTag().put("State", state.writeToNBT());
    }

    public class ResourceSelector implements IResourceSelector<T> {
        private final ItemStack selectedItem;
        private final Player selectedPlayer;

        public ResourceSelector(ItemArgHolder holder) {
            this.selectedItem = holder.getItemStack();
            this.selectedPlayer = holder.getPlayer();
        }

        @Override
        public ResourceState<T> getResourceState() {
            return getModelState(this.selectedItem);
        }

        @Override
        public void updateResourceState() {
        }

        @Override
        public int[] getSelectorPos() {
            return new int[3];
        }

        @Override
        public boolean closeGui(ResourceState par1) {
            setModelState(this.selectedItem, par1);
            jp.ngt.ngtlib.network.PacketNBT.sendToServer(this.selectedPlayer, this.selectedItem);
            return true;
        }
    }

    public ResourceLocation getCustomIconTexture(ItemStack itemStack) {
        if (!ModelPackManager.INSTANCE.modelLoaded) {
            return null;
        }
        ResourceState<T> state = this.getModelState(itemStack);
        if (state == null) {
            return null;
        }
        T resourceSet = state.getResourceSet();
        if (resourceSet == null || resourceSet.isDummy()) {
            return null;
        }
        Object cfg = resourceSet.getConfig();
        if (!(cfg instanceof ModelConfig)) {
            return null;
        }
        String tex = ((ModelConfig) cfg).customIconTexture;
        if (tex == null || tex.isEmpty()) {
            return null;
        }
        return ModelPackManager.INSTANCE.getResource(tex);
    }
}
