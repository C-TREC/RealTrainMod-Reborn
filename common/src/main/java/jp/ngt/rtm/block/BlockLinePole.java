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
import jp.ngt.ngtlib.block.BlockContainerCustom;
import tw.com.c_trec.rtmr.ngtlib.block.LegacyBlockProps;
import tw.com.c_trec.rtmr.ngtlib.block.LegacyMaterial;
import jp.ngt.ngtlib.item.ItemUtil;
import jp.ngt.rtm.RTMBlock;
import jp.ngt.rtm.RTMItem;
import jp.ngt.rtm.block.tileentity.TileEntityPole;
import jp.ngt.rtm.item.ItemInstalledObject;
import jp.ngt.rtm.item.ItemInstalledObject.IstlObjType;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.HitResult;
import org.jetbrains.annotations.Nullable;

/** linepole / framework. 1.12 isLadder = true -> minecraft:climbable tag. */
public class BlockLinePole extends BlockContainerCustom {
    public BlockLinePole() {
        super(LegacyBlockProps.of(LegacyMaterial.ROCK).hardness(2.0F).resistance(10.0F));
    }

    @Override
    public BlockEntity createNewTileEntity(BlockPos pos, BlockState state) {
        return new TileEntityPole(pos, state);
    }

    @Override
    protected ItemStack getItem(int damage) {
        if (this == RTMBlock.linePole) {
            return ItemUtil.create(RTMItem.installedObject, 1, IstlObjType.LINEPOLE.id);
        } else {
            return ItemUtil.create(RTMBlock.framework, 1, damage);
        }
    }

    /**
     * 接続先の座標を指定
     *
     * @param type 0:同一ブロックのみ, 1:不透明ブロック, 2:全ブロック
     */
    public static boolean isConnected(BlockGetter world, int x, int y, int z, int type) {
        BlockPos pos = new BlockPos(x, y, z);
        BlockState state = world.getBlockState(pos);
        Block block = state.getBlock();
        boolean isPole = (block == RTMBlock.linePole || block == RTMBlock.framework);
        if (type == 0) {
            return isPole;
        } else if (type == 1) {
            // 1.12 IBlockState#isOpaqueCube
            return isPole || state.isSolidRender(world, pos);
        } else if (type == 2) {
            // 1.12: !(material == AIR || material.isLiquid())
            return !(state.isAir() || state.liquid());
        }
        return true;
    }

    @Override
    protected boolean onBlockActivated(BlockArgHolder holder, float hitX, float hitY, float hitZ) {
        return BlockOrnamentMain.onBlockActivated(holder);
    }

    @Override
    public ItemStack getPickBlock(BlockState state, @Nullable HitResult target, Level world, BlockPos pos, @Nullable Player player) {
        return BlockOrnamentMain.getPickBlock(world, pos, ItemInstalledObject.IstlObjType.LINEPOLE);
    }
}
