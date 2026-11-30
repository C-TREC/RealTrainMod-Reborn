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

package jp.ngt.rtm.entity.train;

import jp.ngt.rtm.RTMEntity;
import jp.ngt.rtm.RTMResource;
import net.minecraft.world.entity.EntityType;
import jp.ngt.rtm.modelpack.ResourceType;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.Level;

public final class EntityTanker extends EntityTrainBase {
    public EntityTanker(EntityType<? extends EntityTanker> type, Level world) {
        super(type, world);
    }

    public EntityTanker(Level world) {
        this(RTMEntity.type(EntityTanker.class), world);
    }

    public EntityTanker(Level world, String s) {
        this(world);
    }

    @Override
    protected void readEntityFromNBT(CompoundTag nbt) {
        super.readEntityFromNBT(nbt);
    }

    @Override
    protected void writeEntityToNBT(CompoundTag nbt) {
        super.writeEntityToNBT(nbt);
    }

    @Override
    protected ResourceType getSubType() {
        return RTMResource.TRAIN_TC;
    }
}