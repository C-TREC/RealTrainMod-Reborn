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

import jp.ngt.rtm.block.tileentity.TileEntityMovingMachine;
import jp.ngt.rtm.entity.vehicle.EntityVehicleBase;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.core.Direction;
import net.minecraft.core.Rotations;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.Shapes;

import java.util.List;

/**
 * Moving machine collision box (one per captured block with a box). Name mapping: 1.12 {@code setPosition} = 1.20
 * {@link #setPos} (the box comes from {@link #makeBoundingBox}), {@code setEntityBoundingBox} = setBoundingBox,
 * {@code getCollisionBoundingBox() = box} = {@link #canBeCollidedWith()}, {@code canBeCollidedWith} =
 * {@link #isPickable()}.
 */
public class EntityMMBoundingBox extends Entity {
    private static final EntityDataAccessor<Rotations> AABB_F = SynchedEntityData.defineId(EntityMMBoundingBox.class, EntityDataSerializers.ROTATIONS);
    private static final EntityDataAccessor<Rotations> AABB_L = SynchedEntityData.defineId(EntityMMBoundingBox.class, EntityDataSerializers.ROTATIONS);

    private TileEntityMovingMachine movingMachine;
    private boolean checkCollision;
    private AABB aabb = new AABB(0.0D, 0.0D, 0.0D, 0.0D, 0.0D, 0.0D);

    public EntityMMBoundingBox(EntityType<?> type, Level world) {
        super(type, world);
        // 1.12 setSize(1.0F, 1.0F): the registered type size (RTMEntity)
    }

    public EntityMMBoundingBox(Level world) {
        this(jp.ngt.rtm.RTMEntity.type(EntityMMBoundingBox.class), world);
    }

    public EntityMMBoundingBox(Level world, TileEntityMovingMachine tile, boolean p3) {
        this(world);
        this.movingMachine = tile;
        this.checkCollision = p3;
    }

    @Override
    protected void defineSynchedData() {
        this.entityData.define(AABB_F, new Rotations(-1.0F, 0.0F, 0.0F));
        this.entityData.define(AABB_L, new Rotations(0.0F, 0.0F, 0.0F));
    }

    @Override
    public boolean canBeCollidedWith() {
        return true; // 1.12 getCollisionBoundingBox() = getEntityBoundingBox()
    }

    @Override
    public boolean isPushable() {
        return false; // 1.12 canBePushed
    }

    @Override
    public boolean isPickable() {
        return true; // 1.12 canBeCollidedWith
    }

    @Override
    protected Entity.MovementEmission getMovementEmission() {
        return Entity.MovementEmission.NONE; // 1.12 canTriggerWalking false
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag nbt) {
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag nbt) {
    }

    public void setAABB(AABB par1) {
        this.setBoundingBox(par1);
        this.entityData.set(AABB_F, new Rotations((float) (par1.minX - 0.5F), (float) (par1.minY), (float) (par1.minZ - 0.5F)));
        this.entityData.set(AABB_L, new Rotations((float) (par1.maxX - 0.5F), (float) (par1.maxY), (float) (par1.maxZ - 0.5F)));
    }

    /**
     * オフセットなしのAABB(元ブロックのサイズ由来)
     */
    private AABB getAABB() {
        if (this.entityData == null) {
            return new AABB(0.0D, 0.0D, 0.0D, 0.0D, 0.0D, 0.0D);
        }
        Rotations roF = this.entityData.get(AABB_F);
        Rotations roL = this.entityData.get(AABB_L);
        if (roF.getX() == -1.0F) {
            return new AABB(0.0D, 0.0D, 0.0D, 0.0D, 0.0D, 0.0D);
        }
        return new AABB(roF.getX(), roF.getY(), roF.getZ(), roL.getX(), roL.getY(), roL.getZ());
    }

    /**
     * 1.12 onUpdate (no Entity#onUpdate: no base tick)
     */
    @Override
    public void tick() {
        if (!this.level().isClientSide) {
            if (this.movingMachine == null) {
                this.discard(); // 1.12 setDead
            }
        }
    }

    private void applyCollisionToEntities(double dx, double dy, double dz) {
        this.aabb = this.getAABB();
        double d0 = 0.41999998688697815D + (dy < 0.0D ? -dy : 0.0D);
        this.aabb = this.aabb.move(this.getX(), this.getY() + d0, this.getZ());

        List<Entity> list = this.level().getEntities(this, this.aabb);
        for (int i = 0; i < list.size(); ++i) {
            Entity entity = list.get(i);
            if (!(entity instanceof EntityMMBoundingBox)) {
                this.moveEntity(entity, dx, dy, dz);
            }
        }
    }

    private void moveEntity(Entity entity, double dx, double dy, double dz) {
        AABB entityBB = entity.getBoundingBox();
        AABB myBB = this.getBoundingBox();
        double y0 = myBB.maxY - entityBB.minY;
        boolean flag = false;
        if (this.inY(entity, dy))//接してるor上部に入り込んでる
        {
            if (this.onY(entity, dy)) {
                if (this.inXAndZ(entity))//XZの範囲内に居る時のみ処理
                {
                    double y1 = myBB.maxY - (entityBB.minY + dy);
                    if (y1 != 0.0D) {
                        dy += y1;
                    }
                    entity.fallDistance = 0.0F;
                    Vec3 m = entity.getDeltaMovement();
                    entity.setDeltaMovement(m.x, 0.0D, m.z);
                    entity.setOnGround(true);//falseだとXZ移動がぬるっとする
                    flag = true;
                }
            } else//上に乗ってないものとする
            {
                if (this.inXOrZ(entity)) {
                    dy = 0.0D;
                    // 1.12 AxisAlignedBB#calculateXOffset / calculateZOffset
                    dx = Shapes.create(myBB).collide(Direction.Axis.X, entityBB, dx);
                    dz = Shapes.create(myBB).collide(Direction.Axis.Z, entityBB, dz);
                    flag = true;
                }
            }

            if (flag) {
                // 1.12 Entity#getYOffset of the entity (player -0.35)
                double d0 = entityBB.minY + dy + EntityVehicleBase.getLegacyYOffset(entity);

				/*if(entity.canBePushed() || (entity instanceof EntityPlayer))
				{
					entity.moveEntity(dx, dy, dz);

				}
				else
				{
					entity.setPosition(entity.posX + dx, d0, entity.posZ + dz);
				}*/

                if (this.level().isClientSide) {
                    //Playerは鯖側での位置更新は無効化される?
                    //C03PacketPlayer,EntityClientPlayerMP,NetHandlerPlayServer.processPlayer(C03)
                    //if(entity instanceof EntityPlayer)
                    {
                        entity.setPos(entity.getX() + dx, d0, entity.getZ() + dz);
                    }
                } else {
                    if (!(entity instanceof Player)) {
                        entity.setPos(entity.getX() + dx, d0, entity.getZ() + dz);
                        entity.hurtMarked = true; // 1.12 velocityChanged
                    }
                }
            }
        }
    }

    private boolean inY(Entity entity, double moveY) {
        AABB entityBB = entity.getBoundingBox();
        AABB myBB = this.getBoundingBox();
        if (moveY > 0.0D) {
            return entityBB.minY <= myBB.maxY && entityBB.maxY > myBB.minY;
        } else {
            return entityBB.minY <= myBB.maxY - moveY && entityBB.maxY > myBB.minY;
        }
    }

    private boolean onY(Entity entity, double moveY) {
        AABB entityBB = entity.getBoundingBox();
        AABB myBB = this.getBoundingBox();
        double d0 = 0.21;
        if (moveY > 0.0D) {
            return entityBB.minY >= myBB.maxY - moveY - d0 && entityBB.minY <= myBB.maxY;
        } else {
            return entityBB.minY >= myBB.maxY - d0 && entityBB.minY <= myBB.maxY - moveY;
        }
    }

    private boolean inXAndZ(Entity entity) {
        return entity.getX() >= this.aabb.minX && entity.getX() < this.aabb.maxX
                && entity.getZ() >= this.aabb.minZ && entity.getZ() < this.aabb.maxZ;
    }

    private boolean inXOrZ(Entity entity) {
        return (entity.getX() >= this.aabb.minX && entity.getX() < this.aabb.maxX)
                || (entity.getZ() >= this.aabb.minZ && entity.getZ() < this.aabb.maxZ);
    }

    @Override
    public boolean hurt(DamageSource damage, float par2) {
        return false;
    }

    public void moveMM(double x, double y, double z) {
        //this.setPosition(this.posX + x, this.posY + y, this.posZ + z);
        this.applyCollisionToEntities(x, y, z);
        this.xo = this.getX();
        this.yo = this.getY();
        this.zo = this.getZ();
    }

    /**
     * 1.12 setPosition: the box is the synced block box at the position
     */
    @Override
    protected AABB makeBoundingBox() {
        return this.getAABB().move(this.getX(), this.getY(), this.getZ());
    }

    @Override
    public void move(MoverType type, Vec3 movement) {
    }

    @Override
    public void push(double par1, double par3, double par5) {
        // 1.12 addVelocity: empty
    }

    /**
     * 1.12 setPositionAndRotation: position (and previous position) only, then the entities on it
     */
    public void setPositionAndRotation(double x, double y, double z, float yaw, float pitch) {
        this.setPosRaw(x, y, z);
        this.xo = x;
        this.yo = y;
        this.zo = z;
        this.moveMM(0.0D, 0.0D, 0.0D);
    }

    @Override
    public void lerpTo(double x, double y, double z, float yaw, float pitch, int count, boolean teleport) {
        // 1.12 setPositionAndRotationDirect (client): empty
    }

    @Environment(EnvType.CLIENT)
    public static void handleMMMovement(Level world, int[] ids, double moveX, double moveY, double moveZ) {
		/*for(int i = 0; i < ids.length; ++i)
		{
			EntityMMBoundingBox entity = (EntityMMBoundingBox)world.getEntityByID(ids[i]);
			entity.moveMM(moveX, moveY, moveZ);
		}*/

        for (int pass = 0; pass < 2; ++pass) {
            for (int i = 0; i < ids.length; ++i) {
                Entity e = world.getEntity(ids[i]);
                EntityMMBoundingBox entity = (EntityMMBoundingBox) e;
                if (entity != null) {
                    switch (pass) {
                        case 0:
                            entity.setPos(entity.getX() + moveX, entity.getY() + moveY, entity.getZ() + moveZ);
                            break;
                        case 1:
                            entity.moveMM(moveX, moveY, moveZ);
                            break;
                    }
                }
            }
        }
    }
}
