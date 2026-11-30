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

package jp.ngt.rtm.entity;

import jp.ngt.ngtlib.item.ItemUtil;
import jp.ngt.rtm.RTMEntity;
import jp.ngt.rtm.RTMItem;
import jp.ngt.rtm.RTMResource;
import jp.ngt.rtm.item.ItemInstalledObject.IstlObjType;
import jp.ngt.rtm.modelpack.ResourceType;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;

public class EntityBumpingPost extends EntityInstalledObject {
    public EntityBumpingPost(EntityType<? extends EntityBumpingPost> type, Level par1) {
        super(type, par1);
        // 1.12 setSize(1.5F, 1.5F): the registered type size (RTMEntity)
    }

    public EntityBumpingPost(Level par1) {
        this(RTMEntity.type(EntityBumpingPost.class), par1);
    }

    @Override
    protected void dropItems() {
        this.spawnAtLocation(ItemUtil.create(RTMItem.installedObject, 1, IstlObjType.BUMPING_POST.id), 0.0F);
    }

    @Override
    public ResourceType getSubType() {
        return RTMResource.MACHINE_BUMPINGPOST;
    }
}
