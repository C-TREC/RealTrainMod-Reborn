package tw.com.c_trec.rtmr.ngtlib.entity;

import net.minecraft.world.phys.AABB;

/**
 * 1.12 {@code Entity#getCollisionBoundingBox()} that differs from the entity box: the solid box other entities
 * collide with when they move (tw.com.c_trec.rtmr.mixin.EntityCollisionMixin; 1.20 uses the entity box).
 */
public interface ILegacyCollisionBox {
    AABB getLegacyCollisionBox();
}
