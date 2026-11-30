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

package jp.ngt.rtm.entity.vehicle;

import jp.ngt.rtm.modelpack.ResourceType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/**
 * 1.12 EntityRopeway: unfinished in 1.12 (generated stubs return null) and never registered (no entity id, no
 * renderer), so it cannot exist in a world. Ported as the same unregistered class.
 */
public class EntityRopeway extends EntityVehicle {
    public EntityRopeway(net.minecraft.world.entity.EntityType<?> type, Level world) {
        super(type, world);
    }

    @Override
    protected ItemStack getVehicleItem() {
        // TODO 自動生成されたメソッド・スタブ
        return null;
    }

    @Override
    protected ResourceType getSubType() {
        // TODO 自動生成されたメソッド・スタブ
        return null;
    }

}
