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

package jp.ngt.rtm.item;

import jp.ngt.ngtlib.event.TickProcessQueue;
import jp.ngt.ngtlib.item.ItemArgHolderBase.ItemArgHolder;
import jp.ngt.ngtlib.item.ItemCustom;
import jp.ngt.ngtlib.item.ItemUtil;
import jp.ngt.ngtlib.util.PermissionManager;
import jp.ngt.rtm.RTMConfig;
import jp.ngt.rtm.RTMCore;
import jp.ngt.rtm.RTMItem;
import jp.ngt.rtm.RTMSound;
import jp.ngt.rtm.entity.EntityBullet;
import jp.ngt.rtm.item.ItemAmmunition.BulletType;
import net.fabricmc.api.EnvType;
import net.minecraft.ChatFormatting;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.Level;

import java.util.List;

/**
 * 1.12: max damage = magazine size (damage = used rounds).
 * <p>
 * AppleExtended behavior kept: {@link #onUsingGun} returns true only for the razer gun, so the other guns never use
 * up their rounds (KaizPatchX returns true after every shot: its guns empty and need a magazine).
 * 1.12 crash kept as a logged error: a non-player using a gun (1.12 ClassCastException in onUsingTick).
 */
public class ItemGun extends ItemCustom {
    public static final int INTERVAL = 2;

    public final GunType gunType;

    public ItemGun(GunType par1) {
        super(new Item.Properties().durability(par1.maxSize)); // 1.12 maxStackSize 1, setMaxDamage(maxSize)
        this.gunType = par1;
    }

    @Override
    protected InteractionResultHolder<ItemStack> onItemRightClick(ItemArgHolder holder) {
        ItemStack itemstack = holder.getItemStack();
        Player player = holder.getPlayer();
        if (itemstack.getDamageValue() < itemstack.getMaxDamage())//0→Max
        {
            player.startUsingItem(holder.getHand()); // 1.12 setActiveHand
        } else//inv.hasItem()判定削除、というかメソッドがない
        {
            if (!player.getAbilities().instabuild && !holder.getWorld().isClientSide) {
                int i0 = this.setMagazine(player);
                if (i0 < itemstack.getMaxDamage()) {
                    ItemUtil.setMetadata(itemstack, i0);
                    player.spawnAtLocation(ItemUtil.create(this.getMagazineFromGunType(), 1, itemstack.getMaxDamage()), 1.0F);
                }
            }
        }

        return holder.success();
    }

    private int setMagazine(Player player) {
        Item magazineItem = this.getMagazineFromGunType();
        for (int i = 0; i < player.getInventory().items.size(); ++i) {
            ItemStack stack = player.getInventory().getItem(i);
            if (stack != null && stack.getItem() == magazineItem) {
                if (stack.getDamageValue() < magazineItem.getMaxDamage()) {
                    player.getInventory().setItem(i, ItemStack.EMPTY);
                    return stack.getDamageValue();
                }
            }
        }
        return 1024;
    }

    @Override
    public void releaseUsing(ItemStack stack, Level worldIn, LivingEntity entityLiving, int timeLeft) {
        // 1.12 onPlayerStoppedUsing: empty
    }

    @Override
    public void onUseTick(Level level, LivingEntity living, ItemStack stack, int count) {
        this.onUsingTick(stack, living, count);
    }

    /** 1.12 Item#onUsingTick (both sides, count = remaining use ticks) */
    public void onUsingTick(ItemStack stack, LivingEntity living, int count) {
        if (!(living instanceof Player)) {
            RTMCore.LOGGER.error("ItemGun: used by {} (not a player: ClassCastException in 1.12), ignored", living);
            return;
        }
        Player player = (Player) living;

        if (stack.getDamageValue() == stack.getMaxDamage()) {
            //player.stopUsingItem();
        } else if (this.onUsingGun(stack, player.level(), player, count)) {
            if (!player.getAbilities().instabuild) {
                if (stack.isDamageableItem()) {
                    ItemUtil.setMetadata(stack, stack.getDamageValue() + 1);
                }
            }
        }
    }

    @Override
    public int getUseDuration(ItemStack itemStack) {
        return this.gunType.useDuration;
    }

    @Override
    public UseAnim getUseAnimation(ItemStack itemStack) {
        return UseAnim.BOW;
    }

    @Override
    public int getEnchantmentValue() {
        return 1;
    }

    // 1.12 isFull3D (client): the item model (handheld)

    /**
     * アイテムを使用している間、Tickごとに呼ばれる
     */
    protected boolean onUsingGun(ItemStack itemstack, Level world, Player player, int count) {
        if (count % INTERVAL > 0) {
            return false;
        }
        if (!this.gunType.rapidFire && count < this.gunType.useDuration) {
            return false;
        }

        if (!world.isClientSide) {
            if (this.gunType == GunType.razer_gun) {
                if (PermissionManager.INSTANCE.hasPermission(player, RTMCore.USE_RAZER)) {
                    RazerBullet bullet = new RazerBullet(player);
                    TickProcessQueue.getInstance(EnvType.SERVER).add(bullet);
                    return true;
                }
            } else {
                if (PermissionManager.INSTANCE.hasPermission(player, RTMCore.USE_GUN)) {
                    EntityBullet bullet = createBullet(world, player, this.gunType);
                    world.addFreshEntity(bullet);
                    RTMCore.proxy.playSound(player, RTMSound.GUN, RTMConfig.gunSoundVol, 1.0F);

                    if (!player.getAbilities().instabuild) {
                        int damage = this.gunType.bulletType.id * 4 + 2;
                        player.spawnAtLocation(ItemUtil.create(RTMItem.bullet, 1, damage), 0.5F);//薬莢ドロップ
                    }
                }
            }
        }

        return false;
    }

    /**
     * 1.12: {@code player instanceof EntityDummyPlayer ? ((EntityDummyPlayer) player).npc.getBullet(gunType)
     * : new EntityBullet(world, player, gunType.speed, gunType.bulletType)}.
     * The EntityDummyPlayer branch is {@link #npcBulletFactory}, set by tw.com.c_trec.rtmr.entity.npc.NPCGuns#init (RTMEntity.init).
     * NPCs fire through it as in 1.12: the guard's ranged AI (EntityAIRangedAttackWithItem) -> EntityNPC#performRangedAttack
     * -> use on the dummy player -> EntityNPC tick -> onUsingTick. The dummy player is creative (1.12), so an NPC never
     * uses up rounds nor drops shells; on a multiplayer server it needs the useGun permission (its name "HogeHoge" or
     * "all", as 1.12: it is not an op).
     */
    private static EntityBullet createBullet(Level world, Player player, GunType gunType) {
        if (npcBulletFactory != null) {
            EntityBullet bullet = npcBulletFactory.apply(player, gunType);
            if (bullet != null) {
                return bullet;
            }
        }
        return new EntityBullet(world, player, gunType.speed, gunType.bulletType);
    }

    /**
     * port hook for the NPC track: returns the NPC's bullet when {@code player} is an EntityDummyPlayer (1.12
     * {@code ((EntityDummyPlayer) player).npc.getBullet(gunType)}), else null.
     */
    public static java.util.function.BiFunction<Player, GunType, EntityBullet> npcBulletFactory;

    @Override
    protected void addInformation(ItemArgHolder holder, List<String> list, TooltipFlag flag) {
        int max = holder.getItemStack().getMaxDamage();
        list.add(ChatFormatting.GRAY + "Bullet:" + String.valueOf(max - holder.getItemStack().getDamageValue()) + "/" + String.valueOf(max));
    }

    public Item getMagazineFromGunType() {
        switch (this.gunType) {
            case handgun:
                return RTMItem.magazine_handgun;
            case rifle:
                return RTMItem.magazine_rifle;
            case autoloading_rifle:
                return RTMItem.magazine_alr;
            case sniper_rifle:
                return RTMItem.magazine_sr;
            case smg:
                return RTMItem.magazine_smg;
            case amr:
                return RTMItem.magazine_amr;
            case razer_gun:
                return RTMItem.razer_gun;
            default:
                break;
        }
        return RTMItem.magazine_handgun;
    }

    public enum GunType {
        handgun(BulletType.handgun_9mm, 10, 16, 4.5F, false),
        rifle(BulletType.rifle_7_62mm, 5, 16, 7.5F, false),
        autoloading_rifle(BulletType.rifle_7_62mm, 30, 6, 7.5F, true),
        sniper_rifle(BulletType.rifle_7_62mm, 10, 20, 7.5F, false),
        smg(BulletType.handgun_9mm, 30, 6, 4.5F, true),
        amr(BulletType.rifle_12_7mm, 10, 24, 9.0F, false),
        razer_gun(BulletType.rifle_12_7mm, 10, 60, 150.0F, false);

        public final BulletType bulletType;
        public final int maxSize;
        public final int useDuration;
        public final float speed;
        public boolean rapidFire;

        private GunType(BulletType par1, int par2, int par3, float par4, boolean par5) {
            this.bulletType = par1;
            this.maxSize = par2;
            this.useDuration = par3;
            this.speed = par4;
            this.rapidFire = par5;
        }
    }
}
