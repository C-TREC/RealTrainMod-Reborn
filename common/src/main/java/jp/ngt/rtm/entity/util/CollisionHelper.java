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

package jp.ngt.rtm.entity.util;

import jp.ngt.ngtlib.io.NGTLog;
import jp.ngt.rtm.modelpack.IResourceSelector;
import jp.ngt.rtm.modelpack.ResourceType;
import jp.ngt.rtm.modelpack.modelset.ModelSetBase;
import tw.com.c_trec.rtmr.util.EntityPerfIndex;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.level.entity.EntityTypeTest;

public final class CollisionHelper {
    public static final CollisionHelper INSTANCE = new CollisionHelper();

    private CollisionHelper() {
    }

    public void syncCollisionObj(ResourceType type, ModelSetBase modelSet) {
        if (modelSet.getCollisionObj() != null) {
            Thread thread = new Thread() {
                @Override
                public void run() {
                    modelSet.getCollisionObj().syncCollisionObj(type, modelSet, this);
                }
            };
            tw.com.c_trec.rtmr.fixrtm.rtm.modelpack.init.LoadThreads.lower(thread); // port (user decision 2026-11-13)
            thread.start();
        }
    }

    /**
     * 1.12 onCollison(GetCollisionBoxesEvent): event.getEntity() / getAabb() / getCollisionBoxesList().
     * port: called from tw.com.c_trec.rtmr.mixin.CollisionPartsMixin with the box of Entity#collide (the entity box expanded by
     * the movement, as 1.12 World#getCollisionBoxes in Entity#move); the boxes added here join the collision shapes.
     */
    public void onCollison(Entity eventEntity, AABB box, List<AABB> aabbList) {
        if (eventEntity == null || !(eventEntity instanceof Player)) {
            return;
        }

        double range = 10.5D;//通常0.25
        AABB area = box.inflate(range);
        if (EntityPerfIndex.legacy) {
            this.applyAll(eventEntity, box, area, aabbList, null);
        } else if (EntityPerfIndex.CHECK) {
            this.check(eventEntity, box, area, aabbList);
        } else {
            // port (perf): skip the scan when no IResourceSelector entity of the level near enough has a collision object
            // (the scan would not change anything); else the same scan over the instances of the class those entities
            // share: the same entities that matter, in the same order
            Class<? extends Entity> cls = EntityPerfIndex.collisionCandidateClass(eventEntity.level(), area);
            if (cls != null) {
                this.applyAll(eventEntity, box, area, aabbList, cls);
            }
        }

        boolean debug = false;
        if (debug && !aabbList.isEmpty()) {
            for (int i = 0; i < aabbList.size(); ++i) {
                AABB hit = aabbList.get(i);
                NGTLog.debug("[%d] %3.1f, %3.1f, %3.1f (%3.0f %3.0f %3.0f)",
                        i, hit.maxX - hit.minX, hit.maxY - hit.minY, hit.maxZ - hit.minZ,
                        (hit.maxX + hit.minX) * 0.5D, (hit.maxY + hit.minY) * 0.5D, (hit.maxZ + hit.minZ) * 0.5D);
            }
        }
    }

    /**
     * the entities the 1.12 loop goes through. cls = null: the original Level#getEntities(except, area) (every entity);
     * else Level#getEntities(EntityTypeTest.forClass(cls), area, ...) - the same entity sections in the same order, in
     * each only the instances of cls (ClassInstanceMultiMap#find: in the order of all instances), with the
     * except / NO_SPECTATORS / instanceof tests of the original as predicate
     */
    private static List<? extends Entity> entities(Entity eventEntity, AABB area, Class<? extends Entity> cls) {
        if (cls == null) {
            return eventEntity.level().getEntities(eventEntity, area);
        }
        return eventEntity.level().getEntities(EntityTypeTest.forClass(cls), area,
                e -> e != eventEntity && !e.isSpectator() && e instanceof IResourceSelector);
    }

    /** the 1.12 loop */
    private void applyAll(Entity eventEntity, AABB box, AABB area, List<AABB> aabbList, Class<? extends Entity> cls) {
        for (Entity entity : entities(eventEntity, area, cls)) {
            if (entity.isRemoved() || !(entity instanceof IResourceSelector)) {
                continue;
            }

            ((IResourceSelector) entity).getResourceState().applyCollison(eventEntity, entity, box, aabbList);
        }
    }

    private static List<Entity> effective(List<? extends Entity> list) {
        List<Entity> out = new ArrayList<>();
        for (Entity entity : list) {
            if (!entity.isRemoved() && entity instanceof IResourceSelector && EntityPerfIndex.mayApplyCollision(entity)) {
                out.add(entity);
            }
        }
        return out;
    }

    /**
     * -Drtm.perfcheck: the entities whose applyCollison does anything must be the same in the same order (identity) in
     * the original and the indexed scan, and both must give the same boxes in the same order
     */
    private void check(Entity eventEntity, AABB box, AABB area, List<AABB> aabbList) {
        List<Entity> refEffective = effective(entities(eventEntity, area, null));
        List<AABB> reference = new ArrayList<>();
        this.applyAll(eventEntity, box, area, reference, null);

        Class<? extends Entity> cls = EntityPerfIndex.collisionCandidateClass(eventEntity.level(), area);
        List<Entity> fastEffective = cls == null ? List.of() : effective(entities(eventEntity, area, cls));
        int before = aabbList.size();
        if (cls != null) {
            this.applyAll(eventEntity, box, area, aabbList, cls);
        } else {
            EntityPerfIndex.CHECK_COLLISION_SKIPPED.incrementAndGet();
        }
        List<AABB> fast = aabbList.subList(before, aabbList.size());
        EntityPerfIndex.CHECK_COLLISION.incrementAndGet();
        if (!reference.isEmpty()) {
            EntityPerfIndex.CHECK_COLLISION_BOXES.incrementAndGet();
        }
        boolean sameEntities = refEffective.size() == fastEffective.size();
        for (int i = 0; sameEntities && i < refEffective.size(); ++i) {
            sameEntities = refEffective.get(i) == fastEffective.get(i);
        }
        if (!reference.equals(fast) || !sameEntities) {
            EntityPerfIndex.CHECK_MISMATCH.incrementAndGet();
            jp.ngt.rtm.RTMCore.LOGGER.error("[perfcheck] FAIL collisionParts mismatch for {}: reference {} {}, indexed ({}) {} {}",
                    eventEntity, refEffective, reference, cls, fastEffective, new ArrayList<>(fast));
        }
    }
}
