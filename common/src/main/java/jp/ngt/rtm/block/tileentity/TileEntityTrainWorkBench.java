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

import tw.com.c_trec.rtmr.ngtlib.block.ITickableTileEntity;
import jp.ngt.ngtlib.block.TileEntityCustom;
import jp.ngt.ngtlib.item.ItemUtil;
import jp.ngt.ngtlib.util.NGTRegHandler;
import jp.ngt.ngtlib.util.NGTUtil;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;

import java.util.Arrays;

public class TileEntityTrainWorkBench extends TileEntityCustom implements ITickableTileEntity {
    private ItemStack[] craftSlots = ItemUtil.getEmptyArray(30);

    public static final int Max_CraftingTime = 64;
    private int craftingTime = 0;
    private boolean isCrafting = false;
    private boolean isCreative = false;

    public TileEntityTrainWorkBench(BlockPos pos, BlockState state) {
        super(NGTRegHandler.getTileEntityType(TileEntityTrainWorkBench.class), pos, state);
    }

    @Override
    public void readFromNBT(CompoundTag nbt) {
        super.readFromNBT(nbt);
        // 1.12 always had the world set here; 1.20 loads chunk block entities before the level is set
        if (this.level != null) {
            BlockState state = getWorld().getBlockState(getPos());
            this.getWorld().sendBlockUpdated(this.getPos(), state, state, 0);
        }

        ListTag nbttaglist = nbt.getList("Items", 10);
        Arrays.fill(this.craftSlots, ItemStack.EMPTY);
        for (int i = 0; i < nbttaglist.size(); ++i) {
            CompoundTag nbt1 = nbttaglist.getCompound(i);
            int j = nbt1.getByte("Slot") & 255;
            if (j >= 0 && j < this.craftSlots.length) {
                this.craftSlots[j] = ItemStack.of(nbt1);
            }
        }
    }

    @Override
    public CompoundTag writeToNBT(CompoundTag nbt) {
        super.writeToNBT(nbt);
        ListTag tagList = new ListTag();
        for (int i = 0; i < this.craftSlots.length; ++i) {
            if (this.craftSlots[i] != null) {
                CompoundTag nbt1 = new CompoundTag();
                nbt1.putByte("Slot", (byte) i);
                this.craftSlots[i].save(nbt1);
                tagList.add(nbt1);
            }
        }
        nbt.put("Items", tagList);
        return nbt;
    }

    @Override
    public void update() {
        if (this.isCrafting) {
            if (this.craftingTime < Max_CraftingTime) {
                if (this.isCreative) {
                    this.craftingTime = Max_CraftingTime;
                } else {
                    ++this.craftingTime;
                }
            } else {
                this.craftingTime = 0;
                this.isCrafting = false;
            }
        }
    }

    /** 1.12 IInventory -> 1.20 Container */
    public void readItemsFromTile(Container inventory, Container inv2) {
        for (int i = 0; i < 25; ++i) {
            inventory.setItem(i, this.craftSlots[i]);
        }

        for (int i = 25; i < 30; ++i) {
            inv2.setItem(i - 25, this.craftSlots[i]);
        }
    }

    public void writeItemsToTile(Container inventory, Container inv2) {
        for (int i = 0; i < this.craftSlots.length; ++i) {
            // 1.12 IInventory#getStackInSlot returned EMPTY past the end (25..29, overwritten below); 1.20 throws
            this.craftSlots[i] = i < inventory.getContainerSize() ? inventory.getItem(i) : ItemStack.EMPTY;
        }

        for (int i = 25; i < 30; ++i) {
            this.craftSlots[i] = inv2.getItem(i - 25);
        }
        this.sendPacket();
    }

    public int getCraftingTime() {
        return this.craftingTime;
    }

    public void setCraftingTime(int par1) {
        this.craftingTime = par1;
    }

    public void startCrafting(Player player, boolean sendPacket) {
        this.craftingTime = 0;
        this.isCrafting = true;
        this.isCreative = NGTUtil.isServer() && player.getAbilities().instabuild;
        jp.ngt.rtm.gui.ContainerRTMWorkBench container = (jp.ngt.rtm.gui.ContainerRTMWorkBench) player.containerMenu;
        container.startCrafting();

        if (sendPacket) {
            String s = "StartCrafting";
            jp.ngt.rtm.RTMCore.NETWORK_WRAPPER.sendToServer(new jp.ngt.rtm.network.PacketNotice(jp.ngt.rtm.network.PacketNotice.Side_SERVER, s, this));
        }
    }

    public boolean isCrafting() {
        return this.isCrafting;
    }
}
