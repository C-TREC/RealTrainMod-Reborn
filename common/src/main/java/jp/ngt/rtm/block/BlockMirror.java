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

package jp.ngt.rtm.block;

import jp.ngt.ngtlib.block.BlockContainerCustomWithMeta;
import jp.ngt.ngtlib.block.BlockUtil;
import tw.com.c_trec.rtmr.ngtlib.block.LegacyBlockProps;
import tw.com.c_trec.rtmr.ngtlib.block.LegacyMaterial;
import jp.ngt.rtm.block.tileentity.TileEntityMirror;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.phys.AABB;

import java.util.Collections;
import java.util.List;

/** Meta: Mono_Panel = attached face 0..5 (EnumFace); Hexa_Cube = alpha level 0..15. */
public class BlockMirror extends BlockContainerCustomWithMeta {
    private static final AABB FULL_BLOCK_AABB = new AABB(0.0D, 0.0D, 0.0D, 1.0D, 1.0D, 1.0D);
    public final MirrorType mirrorType;

    public BlockMirror(MirrorType par1) {
        super(LegacyBlockProps.of(LegacyMaterial.GLASS).sound(SoundType.GLASS));
        this.mirrorType = par1;
    }

    @Override
    public BlockEntity createNewTileEntity(BlockPos pos, BlockState state) {
        return new TileEntityMirror(pos, state);
    }

    @Override
    public AABB getBoundingBox(BlockState state, BlockGetter world, BlockPos pos) {
        if (this.mirrorType == MirrorType.Mono_Panel) {
            int meta = BlockUtil.getMetadata(state);
            switch (meta) {
                case 0:
                    return new AABB(0.0F, 0.9375F, 0.0F, 1.0F, 1.0F, 1.0F);//定数化すべし
                case 1:
                    return new AABB(0.0F, 0.0F, 0.0F, 1.0F, 0.0625F, 1.0F);
                case 2:
                    return new AABB(0.0F, 0.0F, 0.9375F, 1.0F, 1.0F, 1.0F);
                case 3:
                    return new AABB(0.0F, 0.0F, 0.0F, 1.0F, 1.0F, 0.0625F);
                case 4:
                    return new AABB(0.9375F, 0.0F, 0.0F, 1.0F, 1.0F, 1.0F);
                case 5:
                    return new AABB(0.0F, 0.0F, 0.0F, 0.0625F, 1.0F, 1.0F);
            }
        }
        return FULL_BLOCK_AABB;
    }

    /** 1.12 dropBlockAsItemWithChance: no drop */
    @Override
    public List<ItemStack> getDrops(BlockState state, LootParams.Builder builder) {
        return Collections.emptyList();
    }

    public enum MirrorType {
        Mono_Panel,
        Hexa_Cube;
    }
}
