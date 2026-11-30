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
import jp.ngt.rtm.block.tileentity.TileEntityCrossingGate;
import jp.ngt.rtm.item.ItemInstalledObject;
import jp.ngt.rtm.item.ItemInstalledObject.IstlObjType;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

public class BlockCrossingGate extends BlockMachineBase {
    public BlockCrossingGate() {
        // 1.12 RTMBlock.init chained .setHardness(1.0F).setResistance(5.0F)
        super(LegacyBlockProps.of(LegacyMaterial.ROCK).sound(SoundType.GLASS).lightOpacity(0).hardness(1.0F).resistance(5.0F));
        this.setAABB(new AABB(0.125F, 0.0F, 0.125F, 0.875F, 3.0F, 0.875F));
    }

    @Override
    public BlockEntity createNewTileEntity(BlockPos pos, BlockState state) {
        return new TileEntityCrossingGate(pos, state);
    }

    /** 1.12 dropBlockAsItemWithChance */
    @Override
    public List<ItemStack> getDrops(BlockState state, LootParams.Builder builder) {
        List<ItemStack> list = new ArrayList<>();
        list.add(ItemUtil.create(RTMItem.installedObject, 1, IstlObjType.CROSSING.id));
        return list;
    }

    @Override
    protected void neighborChanged(BlockArgHolder holder) {
        super.neighborChanged(holder);
        BlockPos pos = holder.getBlockPos();
        this.checkPower(holder.getWorld(), pos.getX(), pos.getY(), pos.getZ());
    }

    /** 1.12 onBlockAdded (called when a different block was replaced) */
    @Override
    public void onPlace(BlockState state, Level world, BlockPos pos, BlockState oldState, boolean isMoving) {
        super.onPlace(state, world, pos, oldState, isMoving);
        if (!oldState.is(state.getBlock())) {
            this.checkPower(world, pos.getX(), pos.getY(), pos.getZ());
        }
    }

    private void checkPower(Level world, int x, int y, int z) {
        TileEntityCrossingGate tile = (TileEntityCrossingGate) BlockUtil.getTileEntity(world, x, y, z);
        // getBlockEntity creates the block entity on demand (IMMEDIATE), as 1.12 World#getTileEntity did
        if (tile != null) {
            tile.isGettingPower = world.getBestNeighborSignal(new BlockPos(x, y, z)) > 0;
        }
    }

    @Override
    public ItemStack getPickBlock(BlockState state, @Nullable HitResult target, Level world, BlockPos pos, @Nullable Player player) {
        return BlockOrnamentMain.getPickBlock(world, pos, ItemInstalledObject.IstlObjType.CROSSING);
    }
}
