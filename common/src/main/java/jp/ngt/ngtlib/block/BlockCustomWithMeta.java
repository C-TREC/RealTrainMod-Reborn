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

package jp.ngt.ngtlib.block;

import tw.com.c_trec.rtmr.ngtlib.block.LegacyBlockProps;

import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;

/**
 * メタデータ持ちブロック
 * <p>1.20: the 1.12 metadata is the state property {@code meta} (0..15), 1:1.
 */
public abstract class BlockCustomWithMeta extends BlockCustom {
    public static final IntegerProperty META = IntegerProperty.create("meta", 0, 15);

    public BlockCustomWithMeta(LegacyBlockProps props) {
        super(props);
        this.registerDefaultState(this.stateDefinition.any().setValue(META, Integer.valueOf(0)));
    }

    @Override
    public BlockState getStateFromMeta(int meta) {
        return this.defaultBlockState().setValue(META, meta & 15);
    }

    @Override
    public int getMetaFromState(BlockState state) {
        return state.getValue(META);
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(META);
    }
}
