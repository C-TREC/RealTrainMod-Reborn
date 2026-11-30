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

package jp.ngt.rtm.electric;

import tw.com.c_trec.rtmr.ngtlib.block.LegacyBlockProps;
import tw.com.c_trec.rtmr.ngtlib.block.LegacyMaterial;
import jp.ngt.ngtlib.item.ItemUtil;
import jp.ngt.rtm.RTMItem;
import jp.ngt.rtm.item.ItemInstalledObject;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/** Meta: attached side 0..5. */
public class BlockInsulator extends BlockConnector {
    public BlockInsulator() {
        // 1.12 RTMBlock.init chained .setHardness(1.0F).setResistance(5.0F)
        super(LegacyBlockProps.of(LegacyMaterial.ROCK).lightOpacity(0).hardness(1.0F).resistance(5.0F));
    }

    @Override
    public BlockEntity createNewTileEntity(BlockPos pos, BlockState state) {
        return new TileEntityInsulator(pos, state);
    }

    @Override
    protected ItemStack getItem(int damage) {
        return ItemUtil.create(RTMItem.installedObject, 1, 3);
    }

    @Override
    protected ItemInstalledObject.IstlObjType istlObjType(int damage) {
        return ItemInstalledObject.IstlObjType.INSULATOR;
    }
}
