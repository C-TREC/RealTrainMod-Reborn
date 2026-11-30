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

package jp.ngt.rtm.block;

import com.anatawa12.fixRtm.rtm.block.BlockOrnamentMain;
import jp.ngt.ngtlib.block.BlockArgHolder;
import jp.ngt.ngtlib.block.BlockUtil;
import tw.com.c_trec.rtmr.ngtlib.block.LegacyBlockProps;
import tw.com.c_trec.rtmr.ngtlib.block.LegacyMaterial;
import jp.ngt.ngtlib.item.ItemUtil;
import jp.ngt.rtm.RTMItem;
import jp.ngt.rtm.block.tileentity.TileEntityTurnstile;
import jp.ngt.rtm.item.ItemInstalledObject;
import jp.ngt.rtm.item.ItemInstalledObject.IstlObjType;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.pathfinder.PathComputationType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import org.jetbrains.annotations.Nullable;

/** Meta: facing 0..3 (ItemInstalledObject places the player yaw quadrant). */
public class BlockTurnstile extends BlockMachineBase {
    private static final float MAX_Y = 1.5F;

    public BlockTurnstile() {
        super(LegacyBlockProps.of(LegacyMaterial.ROCK).lightOpacity(0).hardness(3.0F).resistance(20.0F));
    }

    @Override
    public BlockEntity createNewTileEntity(BlockPos pos, BlockState state) {
        return new TileEntityTurnstile(pos, state);
    }

    @Override
    protected ItemStack getItem(int damage) {
        return ItemUtil.create(RTMItem.installedObject, 1, IstlObjType.TURNSTILE.id);
    }

    @Override
    public AABB getCollisionBoundingBox(BlockState state, BlockGetter world, BlockPos pos) {
        return canThrough(world, pos) ? null : this.getBoundingBox(state, world, pos);
    }

    @Override
    public AABB getBoundingBox(BlockState state, BlockGetter world, BlockPos pos) {
        int meta = BlockUtil.getMetadata(state) & 3;
        if (meta != 2 && meta != 0) {
            return new AABB(0.375F, 0.0F, 0.0F, 0.625F, MAX_Y, 1.0F);
        } else {
            return new AABB(0.0F, 0.0F, 0.375F, 1.0F, MAX_Y, 0.625F);
        }
    }

    // port (limitation): 1.12 isSideSolid (N/S or E/W faces solid by meta) is not reproduced; 1.20 derives face sturdiness from the block shape

    @Override
    public boolean onBlockActivated(BlockArgHolder holder, float hitX, float hitY, float hitZ) {
        Level world = holder.getWorld();
        BlockPos pos = holder.getBlockPos();
        Player player = holder.getPlayer();
        int x = pos.getX();
        int y = pos.getY();
        int z = pos.getZ();

        if (!this.clickMachine(world, x, y, z, player)) {
            ItemStack itemStack = player.getMainHandItem();
            if (itemStack != null && itemStack.getItem() instanceof jp.ngt.rtm.item.ItemTicket) {
                this.openGate(world, x, y, z, player);
                if (((jp.ngt.rtm.item.ItemTicket) itemStack.getItem()).ticketType != 2) {
                    ItemStack itemStack2 = jp.ngt.rtm.item.ItemTicket.consumeTicket(itemStack);
                    if (!world.isClientSide && itemStack2 != null) {
                        popResource(world, new BlockPos(x, y + 1, z), itemStack2); // 1.12 spawnAsEntity
                    }
                }
            }
        }
        return true;
    }

    public void openGate(Level world, int x, int y, int z, Player player) {
        TileEntityTurnstile tile = (TileEntityTurnstile) BlockUtil.getTileEntity(world, x, y, z);
        if (!tile.canThrough()) {
            tile.setCount(30);
            tile.onActivate();
        }
    }

    public static boolean canThrough(BlockGetter world, BlockPos pos) {
        BlockEntity tile = BlockUtil.getTileEntity(world, pos);
        return tile instanceof TileEntityTurnstile && ((TileEntityTurnstile) tile).canThrough();
    }

    /** 1.12 isPassable / getAiPathNodeType: open while the gate is open */
    @Override
    public boolean isPathfindable(BlockState state, BlockGetter world, BlockPos pos, PathComputationType type) {
        return canThrough(world, pos);
    }

    @Override
    public ItemStack getPickBlock(BlockState state, @Nullable HitResult target, Level world, BlockPos pos, @Nullable Player player) {
        return BlockOrnamentMain.getPickBlock(world, pos, ItemInstalledObject.IstlObjType.TURNSTILE);
    }
}
