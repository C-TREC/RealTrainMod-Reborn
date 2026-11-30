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

package jp.ngt.rtm.render;

import jp.ngt.rtm.modelpack.modelset.ModelSetBase;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.Level;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;

@Environment(EnvType.CLIENT)
public abstract class TileEntityPartsRenderer<MS extends ModelSetBase> extends PartsRenderer<BlockEntity, MS> {
    public TileEntityPartsRenderer(String... par1) {
        super(par1);
    }

    public int getMetadata(BlockEntity par1) {
        return par1 == null ? 0 : jp.ngt.ngtlib.block.BlockUtil.getMetadata(((BlockEntity) par1).getBlockState());
    }

    @Override
    public Level getWorld(BlockEntity entity) {
        return entity == null ? null : entity.getLevel();
    }

    public int getX(BlockEntity entity) {
        return entity == null ? 0 : entity.getBlockPos().getX();
    }

    public int getY(BlockEntity entity) {
        return entity == null ? 0 : entity.getBlockPos().getY();
    }

    public int getZ(BlockEntity entity) {
        return entity == null ? 0 : entity.getBlockPos().getZ();
    }
}