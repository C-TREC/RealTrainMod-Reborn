package jp.ngt.ngtlib.entity;

import net.minecraft.world.phys.AABB;

/**
 * 1.12 {@code Entity#getCollisionBoundingBox()} that differs from the entity box: the solid box other entities
 * collide with when they move (jp.ngt.rtm.mixin.EntityCollisionMixin; 1.20 uses the entity box).
 */
public interface ILegacyCollisionBox {
    AABB getLegacyCollisionBox();
}
