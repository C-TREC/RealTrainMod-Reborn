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
import net.minecraft.world.level.Level;

public final class EntityTrainDieselCar extends EntityTrainBase {
    public EntityTrainDieselCar(EntityType<? extends EntityTrainDieselCar> type, Level world) {
        super(type, world);
    }

    public EntityTrainDieselCar(Level world) {
        this(RTMEntity.type(EntityTrainDieselCar.class), world);
    }

    public EntityTrainDieselCar(Level world, String s) {
        this(world);
    }

    @Override
    protected ResourceType getSubType() {
        return RTMResource.TRAIN_DC;
    }
}