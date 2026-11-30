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

package jp.ngt.ngtlib.item;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

@SuppressWarnings("unchecked")
public abstract class ItemArgHolderBase<T extends ItemArgHolderBase> {
    private Level world;
    private BlockPos pos;
    private Player player;
    private Direction facing;

    public Level getWorld() {
        return this.world;
    }

    public T setWorld(Level par1) {
        this.world = par1;
        return (T) this;
    }

    public BlockPos getBlockPos() {
        return this.pos;
    }

    public T setBlockPos(BlockPos par1) {
        this.pos = par1;
        return (T) this;
    }

    public Player getPlayer() {
        return this.player;
    }

    public T setPlayer(Player par1) {
        this.player = par1;
        return (T) this;
    }

    public Direction getFacing() {
        return this.facing;
    }

    public T setFacing(Direction par1) {
        this.facing = par1;
        return (T) this;
    }

    public static class ItemArgHolder extends ItemArgHolderBase<ItemArgHolder> {
        private ItemStack itemStack;
        private InteractionHand hand;

        public ItemStack getItemStack() {
            if (this.itemStack == null) {
                this.itemStack = this.getPlayer().getItemInHand(this.getHand());
            }
            return this.itemStack;
        }

        public ItemArgHolder setItemStack(ItemStack par1) {
            this.itemStack = par1;
            return this;
        }

        public InteractionHand getHand() {
            return this.hand;
        }

        public ItemArgHolder setHand(InteractionHand par1) {
            this.hand = par1;
            return this;
        }

        // 1.12 ActionResult<ItemStack> -> 1.20 InteractionResultHolder<ItemStack>
        public InteractionResultHolder<ItemStack> pass() {
            return InteractionResultHolder.pass(this.getItemStack());
        }

        /** 1.12 SUCCESS: the client swings the arm; 1.20 sidedSuccess avoids a second (server) swing */
        public InteractionResultHolder<ItemStack> success() {
            return InteractionResultHolder.sidedSuccess(this.getItemStack(), this.getWorld() != null && this.getWorld().isClientSide);
        }

        public InteractionResultHolder<ItemStack> fail() {
            return InteractionResultHolder.fail(this.getItemStack());
        }
    }
}
