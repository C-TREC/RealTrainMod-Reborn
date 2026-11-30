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
import jp.ngt.ngtlib.util.NGTUtil;
import jp.ngt.rtm.RTMItem;
import jp.ngt.rtm.block.tileentity.TileEntityPoint;
import jp.ngt.rtm.item.ItemInstalledObject;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import org.jetbrains.annotations.Nullable;

/** Point lever: redstone source (weak = strong = 15 when activated). */
public class BlockPoint extends BlockMachineBase {
    public BlockPoint() {
        // 1.12 RTMBlock.init chained .setHardness(3.0F).setResistance(20.0F)
        super(LegacyBlockProps.of(LegacyMaterial.ROCK).hardness(3.0F).resistance(20.0F));
        this.setAABB(new AABB(0.0F, 0.0F, 0.0F, 1.0F, 0.3125F, 1.0F));
    }

    @Override
    public BlockEntity createNewTileEntity(BlockPos pos, BlockState state) {
        return new TileEntityPoint(pos, state);
    }

    @Override
    public boolean onBlockActivated(BlockArgHolder holder, float hitX, float hitY, float hitZ) {
        Level world = holder.getWorld();
        BlockPos pos = holder.getBlockPos();
        Player player = holder.getPlayer();
        int x = pos.getX();
        int y = pos.getY();
        int z = pos.getZ();

        if (!this.clickMachine(world, x, y, z, player)) {
            BlockEntity tile = BlockUtil.getTileEntity(world, x, y, z);
            if (tile instanceof TileEntityPoint) {
                TileEntityPoint point = (TileEntityPoint) tile;
                if (NGTUtil.isEquippedItem(player, RTMItem.crowbar)) {
                    if (!world.isClientSide) {
                        float f0 = point.getMove();
                        point.setMove(-f0);
                    }
                } else {
                    if (!world.isClientSide) {
                        boolean b0 = point.isActivated();
                        point.setActivated(!b0);
                        world.updateNeighborsAt(pos, this);
                        world.updateNeighborsAt(pos.below(), this);
                    }
                }
                point.onActivate();
                return true;
            }
        }
        return true;
    }

    @Override
    protected int getWeakPower(BlockArgHolder holder) {
        BlockEntity tile = BlockUtil.getTileEntity(holder.getBlockAccess(), holder.getBlockPos());
        boolean b = tile instanceof TileEntityPoint && ((TileEntityPoint) tile).isActivated();
        return b ? 15 : 0;
    }

    @Override
    protected int getStrongPower(BlockArgHolder holder) {
        return this.getWeakPower(holder);
    }

    @Override
    public boolean isSignalSource(BlockState state) {
        return true;
    }

    @Override
    public ItemStack getPickBlock(BlockState state, @Nullable HitResult target, Level world, BlockPos pos, @Nullable Player player) {
        return BlockOrnamentMain.getPickBlock(world, pos, ItemInstalledObject.IstlObjType.POINT);
    }
}
