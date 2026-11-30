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

import jp.ngt.ngtlib.item.ItemUtil;
import jp.ngt.rtm.RTMItem;
import jp.ngt.rtm.RTMResource;
import jp.ngt.rtm.modelpack.ResourceType;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;

public class EntityShip extends EntityVehicle {
    public EntityShip(EntityType<?> type, Level world) {
        super(type, world);
        this.setStepHeight(0.5F);
    }

    /** 1.12 constructor EntityShip(World) */
    public EntityShip(Level world) {
        this(jp.ngt.rtm.RTMEntity.type(EntityShip.class), world);
    }

    @Override
    protected boolean shouldUpdateMotion() {
        return this.wasTouchingWater;
    }

    @Override
    protected void updateMotion(LivingEntity entity, float moveStrafe, float moveForward) {
        super.updateMotion(entity, moveStrafe, moveForward);

        if (this.speed > 0.0D && this.wasTouchingWater) {
            this.rotationRoll = moveStrafe * (float) (this.speed / this.getResourceState().getResourceSet().getConfig().getMaxSpeed(this.onGround())) * -5.0F;
        }
    }

    @Override
    protected void updateFallState() {
        if (!this.wasTouchingWater && !this.onGround()) {
            this.setMotionY(this.getMotionY() - 0.05D);
        } else {
            AABB aabb = this.getBoundingBox();
            aabb = new AABB(aabb.minX, aabb.minY + 0.0625D, aabb.minZ, aabb.maxX, aabb.maxY, aabb.maxZ);
            if (isWaterInBB(this.level(), aabb)) {
                this.setMotionY(this.getMotionY() + 0.05D);
            } else {
                this.setMotionY(0.0D);
            }
        }
    }

    /**
     * 1.12 World#isMaterialInBB(aabb, Material.WATER): a block of water material (1.20 water and bubble column, the
     * 1.19 Material.WATER blocks) in the blocks the box touches
     */
    private static boolean isWaterInBB(Level level, AABB aabb) {
        int x0 = Mth.floor(aabb.minX);
        int x1 = Mth.ceil(aabb.maxX);
        int y0 = Mth.floor(aabb.minY);
        int y1 = Mth.ceil(aabb.maxY);
        int z0 = Mth.floor(aabb.minZ);
        int z1 = Mth.ceil(aabb.maxZ);
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int x = x0; x < x1; ++x) {
            for (int y = y0; y < y1; ++y) {
                for (int z = z0; z < z1; ++z) {
                    Block block = level.getBlockState(pos.set(x, y, z)).getBlock();
                    if (block == Blocks.WATER || block == Blocks.BUBBLE_COLUMN) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    @Override
    protected ItemStack getVehicleItem() {
        return ItemUtil.create(RTMItem.itemVehicle, 1, 1);
    }

    @Override
    protected ResourceType getSubType() {
        return RTMResource.VEHICLE_SHIP;
    }
}
