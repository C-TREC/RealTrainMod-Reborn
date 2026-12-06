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

package jp.ngt.rtm.entity.npc;

import tw.com.c_trec.rtmr.entity.npc.NPCGuns;

import com.anatawa12.fixRtm.rtm.entity.npc.EntityNPCKt;
import jp.ngt.ngtlib.io.NGTLog;
import jp.ngt.ngtlib.math.NGTMath;
import jp.ngt.ngtlib.network.PacketNBT;
import jp.ngt.rtm.RTMCore;
import jp.ngt.rtm.RTMEntity;
import jp.ngt.rtm.RTMResource;
import jp.ngt.rtm.entity.ai.ScriptExecuterNPC;
import jp.ngt.rtm.modelpack.IResourceSelector;
import jp.ngt.rtm.modelpack.cfg.NPCConfig;
import jp.ngt.rtm.modelpack.modelset.ModelSetNPC;
import jp.ngt.rtm.modelpack.state.ResourceState;
import net.minecraft.CrashReportCategory;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.RangedAttackMob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.level.Level;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * 1.12 EntityNPC (EntityTameable) on a 1.20 {@link TamableAnimal}. The 1.12 AI tasks are 1.20 goals (see {@link Role},
 * {@link tw.com.c_trec.rtmr.entity.ai.LegacyEntityAIBase}); NBT keys as in 1.12 (State, Inventory, menu).
 * <p>
 * 1.12 → 1.20 names: onUpdate = {@link #tick()}, onLivingUpdate = {@link #aiStep()}, readFromNBT = {@link #load},
 * read/writeEntityToNBT = read/addAdditionalSaveData, attackEntityFrom = {@link #hurt}, attackEntityAsMob =
 * {@link #doHurtTarget}, processInteract = {@link #mobInteract}, attackEntityWithRangedAttack =
 * {@link #performRangedAttack}, addTrackingPlayer = {@link #startSeenByPlayer}, onDeath = {@link #die}.
 */
public class EntityNPC extends TamableAnimal implements IResourceSelector<ModelSetNPC>, RangedAttackMob {
    private static final EntityDataAccessor<Byte> USING_ITEM = SynchedEntityData.defineId(EntityNPC.class, EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<String> MENU = SynchedEntityData.defineId(EntityNPC.class, EntityDataSerializers.STRING);

    public static final float MAX_HEALTH = 40.0F;
    public static final float FOLLOWING_RANGE = 64.0F;
    public static final float SPEED = 0.45F;
    public static final float ATTACK_POWER = 1.0F;

    private ResourceState<ModelSetNPC> state = new ResourceState<>(RTMResource.NPC, this);
    private ScriptExecuterNPC executer = new ScriptExecuterNPC();
    protected Role myRole = Role.MANNEQUIN;
    private EntityDummyPlayer playerDummy;

    protected int useItemCount;
    protected boolean roleChanged;
    public InventoryNPC inventory = new InventoryNPC(this);

    public EntityNPC(EntityType<? extends EntityNPC> type, Level world) {
        super(type, world);
        this.playerDummy = new EntityDummyPlayer(world, this);
    }

    public EntityNPC(Level world) {
        this(RTMEntity.NPC, world);
    }

    public EntityNPC(Level world, Player player) {
        this(world);
        this.setOwnerUUID(player.getUUID());
    }

    /**
     * 1.12 applyEntityAttributes (registered for rtm:npc and rtm:motorman in {@link RTMEntity})
     */
    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, MAX_HEALTH)
                .add(Attributes.FOLLOW_RANGE, FOLLOWING_RANGE)
                .add(Attributes.MOVEMENT_SPEED, SPEED)
                .add(Attributes.ATTACK_DAMAGE, ATTACK_POWER);
    }

    @Override
    protected void defineSynchedData() {
        super.defineSynchedData();
        this.entityData.define(USING_ITEM, (byte) 0);
        this.entityData.define(MENU, "");
    }

    private void syncData() {
        this.updateResourceState();
    }

    /**
     * 1.12 readFromNBT (also used by PacketNBT)
     */
    @Override
    public void load(CompoundTag nbt) {
        super.load(nbt);
        this.syncData();
    }

    @Override
    public void readAdditionalSaveData(CompoundTag nbt) {
        super.readAdditionalSaveData(nbt);

        this.state.readFromNBT(nbt.getCompound("State"));
        if (this.state.version < 1) {
            String s = nbt.getString("ModelName");
            this.state.setResourceName(s);
        }
        ListTag nbttaglist = nbt.getList("Inventory", Tag.TAG_COMPOUND);
        this.inventory.readFromNBT(nbttaglist);
        this.setMenu(nbt.getString("menu"));
    }

    @Override
    public void addAdditionalSaveData(CompoundTag nbt) {
        super.addAdditionalSaveData(nbt);

        nbt.put("State", this.state.writeToNBT());
        nbt.put("Inventory", this.inventory.writeToNBT(new ListTag()));
        nbt.putString("menu", this.getMenu());
    }

    /** 1.12 createChild */
    @Override
    public AgeableMob getBreedOffspring(ServerLevel level, AgeableMob entity) {
        return null;
    }

    /** 1.12 canDespawn false */
    @Override
    public boolean removeWhenFarAway(double distance) {
        return false;
    }

    /** 1.12 getYOffset 0.0 (riding offset, see EntityVehicleBase#getLegacyYOffset) */
    public double getYOffset() {
        return 0.0D;
    }

    /** 1.12 getExperiencePoints */
    @Override
    public int getExperienceReward() {
        return 0;
    }

    // 1.12 dropFewItems: empty; 1.20 has no per-mob drop besides the loot table (there is none for rtm:npc)

    /**
     * 1.12 onUpdate
     */
    @Override
    public void tick() {
        if (this.inventory.isOpening) {
            return;
        }

        super.tick();

        this.playerDummy.setPos(this.getX(), this.getY(), this.getZ());
        this.playerDummy.setYRot(this.getYRot());
        this.playerDummy.setXRot(this.getXRot());

        if (this.isUsingItem()) {
            ItemStack item = this.getHeldItem();
            boolean hasGun = NPCGuns.isGun(item);

            if (!hasGun || this.useItemCount > NPCGuns.getMaxItemUseDuration(item)) {
                if (!this.level().isClientSide) {
                    if (hasGun) {
                        NPCGuns.onPlayerStoppedUsing(item, this.level(), this.playerDummy, this.useItemCount);
                    }
                    this.setUseItem(false);
                }
                this.useItemCount = 0;
            } else {
                if (!this.level().isClientSide) {
                    NPCGuns.onUsingTick(item, this.playerDummy, this.useItemCount);
                }
            }

            ++this.useItemCount;
        } else {
            this.useItemCount = 0;
        }

        if (!this.level().isClientSide) {
            this.executer.execScript(this);
        }
    }

    /**
     * 1.12 onLivingUpdate (a mannequin skips all of it: no movement, physics or AI, as in 1.12)
     */
    @Override
    public void aiStep() {
        if (this.myRole != Role.MANNEQUIN) {
            super.aiStep();

            if (!this.level().isClientSide) {
                this.healNPC();
            }
        }

        if (this.roleChanged) {
            this.roleChanged = false;
            this.myRole = Role.getRole(this.state.getConfigSet().getConfig().role); // port (lazy construct, 0.3.6): config only
            this.myRole.init(this);
            this.onInventoryChanged();
        }
    }

    private void debugCurrentAI() {
        this.goalSelector.getRunningGoals().forEach(goal -> NGTLog.debug("AI:%s", goal.getGoal().getClass().getSimpleName()));
    }

    /** 1.12 public field tasks */
    public net.minecraft.world.entity.ai.goal.GoalSelector getTasks() {
        return this.goalSelector;
    }

    /** 1.12 public field targetTasks */
    public net.minecraft.world.entity.ai.goal.GoalSelector getTargetTasks() {
        return this.targetSelector;
    }

    public Role getRole() {
        return this.myRole;
    }

    /**
     * 1.12 addTrackingPlayer
     */
    @Override
    public void startSeenByPlayer(ServerPlayer player) {
        super.startSeenByPlayer(player);
        this.syncData();
    }

    protected void healNPC() {
        if (this.tickCount % 3 == 0 && this.getHealth() < this.getMaxHealth()) {
            int index = this.inventory.hasFood();
            if (index >= 0) {
                ItemStack stack = this.inventory.getItem(index);
                this.heal((float) stack.getItem().getFoodProperties().getNutrition());
                stack.shrink(1);
            }
        }
    }

    /**
     * 1.12 onDeath
     */
    @Override
    public void die(DamageSource source) {
        super.die(source);
        if (!this.level().isClientSide) {
            this.inventory.dropAllItems();
            if (source.getEntity() instanceof Player && !((Player) source.getEntity()).getAbilities().instabuild) {
                this.dropEntity();
            }
        }
    }

    /**
     * 1.12: {@code entityDropItem(new ItemStack(getDropItem(), 1, damage), 0.5F)} where EntityLiving#getDropItem is
     * null, i.e. an empty stack: nothing drops (kept; KaizPatchX drops the NPC item).
     */
    protected void dropEntity() {
        int damage = this instanceof EntityMotorman ? 0 : 1;
    }

    /**
     * 1.12 attackEntityFrom
     */
    @Override
    public boolean hurt(DamageSource damageSource, float par2) {
        Entity attacker = damageSource.getEntity();
        if ((attacker instanceof Player)) {
            if (attacker.equals(this.getOwner())) {
                par2 = 10000.0F;
            } else if (!((Player) attacker).getAbilities().instabuild && this.myRole == Role.MANNEQUIN) {
                return false;
            }
        }

        if (!this.executer.onAttackedFrom(this, attacker)) {
            return false;
        }

        return super.hurt(damageSource, par2);
    }

    /**
     * 1.12 attackEntityAsMob
     */
    @Override
    public boolean doHurtTarget(Entity target) {
        float power = (float) this.getAttributeValue(Attributes.ATTACK_DAMAGE);
        int knockback = 0;
        ItemStack stack = this.getHeldItem();
        DamageSource damSrc = this.damageSources().mobAttack(this);

        if (!this.executer.attackEntity(this, target)) {
            return false;
        }

        if (target instanceof LivingEntity) {
            List<ItemStack> list = new ArrayList<>();
            list.add(stack);
            // 1.12 EnchantmentHelper.getEnchantmentModifierDamage: the protection modifier of the held item (kept)
            power += EnchantmentHelper.getDamageProtection(list, damSrc);
            knockback += EnchantmentHelper.getKnockbackBonus(this);
        }

        boolean flag = target.hurt(damSrc, power);

        if (flag) {
            if (knockback > 0) {
                double vx = -Mth.sin(NGTMath.toRadians(this.getYRot())) * (float) knockback * 0.5F;
                double vz = Mth.cos(NGTMath.toRadians(this.getYRot())) * (float) knockback * 0.5F;
                target.push(vx, 0.1D, vz);
                this.setDeltaMovement(this.getDeltaMovement().multiply(0.6D, 1.0D, 0.6D));
            }

            int j = EnchantmentHelper.getFireAspect(this);

            if (j > 0) {
                target.setSecondsOnFire(j * 4);
            }

            if (target instanceof LivingEntity) {
                EnchantmentHelper.doPostHurtEffects((LivingEntity) target, this);
            }

            EnchantmentHelper.doPostDamageEffects(this, target);
        }

        return flag;
    }

    /**
     * 1.12 attackEntityWithRangedAttack
     */
    @Override
    public void performRangedAttack(LivingEntity target, float strength) {
        if (!this.executer.attackEntity(this, target)) {
            return;
        }

        if (!this.isUsingItem()) {
            ItemStack item = this.getHeldItem();
            if (NPCGuns.isGun(item)) {
                NPCGuns.useItemRightClick(item, this.level(), this.playerDummy);
                this.setUseItem(true);
            }
        }
    }

    /**
     * 1.12 processInteract (returned true)
     */
    @Override
    public InteractionResult mobInteract(Player player, InteractionHand hand) {
        if (!this.level().isClientSide) {
            tw.com.c_trec.rtmr.compat.gui.LegacyGuiHandler.openGui(player, RTMCore.MODID, RTMCore.guiIdNPC, this.level(), this.getId(), 0, 0);
        }
        return InteractionResult.CONSUME; // 1.12 true: handled, no arm swing (as EntityBogie)
    }

    public boolean isUsingItem() {
        return this.entityData.get(USING_ITEM) == 1;
    }

    public void setUseItem(boolean par1) {
        byte value = (byte) (par1 ? 1 : 0);
        this.entityData.set(USING_ITEM, value);
    }

    public int getItemUseCount() {
        return this.useItemCount;
    }

    public String getMenu() {
        return this.entityData.get(MENU);
    }

    public void setMenu(String s) {
        this.entityData.set(MENU, s);
    }

    /** 1.12 damageArmor */
    @Override
    public void hurtArmor(DamageSource source, float damage) {
        this.inventory.damageArmor(this, damage);
    }

    /** 1.12 getTotalArmorValue */
    @Override
    public int getArmorValue() {
        return this.inventory.getTotalArmorValue();
    }

    /**
     * 1.12 getItemStackFromSlot: main hand = inventory slot 0, armor = armor inventory (0 feet .. 3 head)
     */
    @Override
    public ItemStack getItemBySlot(EquipmentSlot slot) {
        if (this.inventory == null) {
            return ItemStack.EMPTY; // port: the 1.20 super constructors run before the field initializers
        }
        if (slot == EquipmentSlot.MAINHAND) {
            return this.inventory.mainInventory[0];
        } else if (slot == EquipmentSlot.OFFHAND) {
            return ItemStack.EMPTY;
        } else {
            return this.inventory.armorInventory[slot.getIndex()];
        }
    }

    /** 1.12 getHeldEquipment */
    @Override
    public Iterable<ItemStack> getHandSlots() {
        return Arrays.<ItemStack>asList(this.getHeldItem());
    }

    public ItemStack getHeldItem() {
        return this.inventory.mainInventory[0];
    }

    /** 1.12 setItemStackToSlot */
    @Override
    public void setItemSlot(EquipmentSlot slot, ItemStack stack) {
        if (this.inventory == null) {
            return;
        }
        if (slot == EquipmentSlot.MAINHAND) {
            this.inventory.mainInventory[0] = stack;
        } else if (slot == EquipmentSlot.OFFHAND) {
            ;
        } else {
            this.inventory.armorInventory[slot.getIndex()] = stack;
        }
    }

    /** 1.12 getArmorInventoryList */
    @Override
    public Iterable<ItemStack> getArmorSlots() {
        if (this.inventory == null) {
            return Arrays.asList(ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY);
        }
        return Arrays.<ItemStack>asList(this.inventory.armorInventory);
    }

    /**
     * 1.12 getName: the model name (1.20 returns a Component, so the same text is wrapped)
     */
    @Override
    public Component getName() {
        return Component.literal(this.getResourceState().getName());
    }

    @Override
    public void updateResourceState() {
        this.roleChanged = true;

        if (this.level() == null || !this.level().isClientSide) {
            PacketNBT.sendToClient(this);
        }
    }

    @Override
    public int[] getSelectorPos() {
        return new int[]{this.getId(), jp.ngt.rtm.network.PacketSelectResource.ENTITY_Y, 0}; // port: was -1
    }

    @Override
    public boolean closeGui(ResourceState par1) {
        return true;
    }

    public boolean isMotorman() {
        return false;
    }

    public void onInventoryChanged() {
        this.myRole.onInventoryChanged(this);

        NPCConfig cfg = this.getResourceState().getResourceSet().getConfig();
        this.getAttribute(Attributes.MAX_HEALTH).setBaseValue(cfg.health);
        this.getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(cfg.speed);
        this.getAttribute(Attributes.ATTACK_DAMAGE).setBaseValue(cfg.damage);
    }

    public jp.ngt.rtm.entity.EntityBullet getBullet(jp.ngt.rtm.item.ItemGun.GunType type) {
        if (this.getTarget() == null) {
            return new jp.ngt.rtm.entity.EntityBullet(this.level(), this, type.speed, type.bulletType);
        }
        return new jp.ngt.rtm.entity.EntityBullet(this.level(), this, this.getTarget(), type.speed, type.bulletType);
    }

    @Override
    public ResourceState<ModelSetNPC> getResourceState() {
        return this.state;
    }

    /** the 1.12 player stand-in passed to item methods (guns) */
    public EntityDummyPlayer getPlayerDummy() {
        return this.playerDummy;
    }

    // 1.12 setSwingingArms: empty (1.20 RangedAttackMob has no such method)

    @Override
    public void fillCrashReportCategory(CrashReportCategory category) {
        super.fillCrashReportCategory(category);
        EntityNPCKt.addEntityCrashInfo(this, category);
    }
}
