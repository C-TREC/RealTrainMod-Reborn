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
import jp.ngt.ngtlib.block.BlockContainerCustomWithMeta;
import tw.com.c_trec.rtmr.ngtlib.block.LegacyBlockProps;
import tw.com.c_trec.rtmr.ngtlib.block.LegacyMaterial;
import jp.ngt.ngtlib.item.ItemUtil;
import jp.ngt.rtm.RTMItem;
import jp.ngt.rtm.block.tileentity.TileEntityFluorescent;
import jp.ngt.rtm.item.ItemInstalledObject;
import jp.ngt.rtm.item.ItemInstalledObject.IstlObjType;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import org.jetbrains.annotations.Nullable;

/**
 * Meta: installed-object damage (0 glass fluorescent, 2 broken fluorescent; ItemInstalledObject places i1).
 * 1.12 getLightValue returned a random 0/4/8/12 for meta 2 (flicker) and 15 otherwise: here the state property
 * {@link tw.com.c_trec.rtmr.ngtlib.block.LegacyLight#LIGHT}, kept in sync by TileEntityFluorescent.
 */
public class BlockFluorescent extends BlockContainerCustomWithMeta {
    public BlockFluorescent() {
        super(LegacyBlockProps.of(LegacyMaterial.GLASS).sound(SoundType.GLASS).lightLevel(1.0F).resistance(5.0F).lightOpacity(0).hardness(1.0F));
    }

    @Override
    protected void createBlockStateDefinition(net.minecraft.world.level.block.state.StateDefinition.Builder<net.minecraft.world.level.block.Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(tw.com.c_trec.rtmr.ngtlib.block.LegacyLight.LIGHT);
    }

    /** 1.12 NULL_AABB collision */
    @Override
    public AABB getCollisionBoundingBox(BlockState state, BlockGetter world, BlockPos pos) {
        return null;
    }

    @Override
    public BlockEntity createNewTileEntity(BlockPos pos, BlockState state) {
        return new TileEntityFluorescent(pos, state);
    }

    @Override
    protected ItemStack getItem(int damage) {
        return ItemUtil.create(RTMItem.installedObject, 1, IstlObjType.FLUORESCENT.id);
    }

    @Override
    protected boolean onBlockActivated(BlockArgHolder holder, float hitX, float hitY, float hitZ) {
        return BlockOrnamentMain.onBlockActivated(holder);
    }

    @Override
    public ItemStack getPickBlock(BlockState state, @Nullable HitResult target, Level world, BlockPos pos, @Nullable Player player) {
        return BlockOrnamentMain.getPickBlock(world, pos, ItemInstalledObject.IstlObjType.FLUORESCENT);
    }
}
