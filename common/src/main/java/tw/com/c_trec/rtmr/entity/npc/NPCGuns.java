package tw.com.c_trec.rtmr.entity.npc;

import jp.ngt.rtm.entity.npc.EntityDummyPlayer;
import jp.ngt.rtm.entity.npc.EntityNPC;
import jp.ngt.rtm.entity.npc.RenderNPC;
import jp.ngt.rtm.entity.npc.Role;

import jp.ngt.rtm.item.ItemGun;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/**
 * port: the 1.12 EntityNPC / Role / NPCPartsRenderer / RenderNPC calls on the held ItemGun in one place
 * ({@code item instanceof ItemGun}, getMaxItemUseDuration, onPlayerStoppedUsing, onUsingTick, useItemRightClick).
 */
public final class NPCGuns {
    private NPCGuns() {
    }

    /**
     * 1.12 ItemGun#onUsingGun: {@code player instanceof EntityDummyPlayer ? ((EntityDummyPlayer) player).npc.getBullet(gunType)}
     * (hook of the ported ItemGun); called from RTMEntity.init
     */
    public static void init() {
        ItemGun.npcBulletFactory = (player, type) -> player instanceof EntityDummyPlayer ? ((EntityDummyPlayer) player).npc.getBullet(type) : null;
    }

    /** 1.12 {@code !stack.isEmpty() && stack.getItem() instanceof ItemGun} */
    public static boolean isGun(ItemStack stack) {
        return !stack.isEmpty() && stack.getItem() instanceof ItemGun;
    }

    /** 1.12 ItemStack#getMaxItemUseDuration */
    public static int getMaxItemUseDuration(ItemStack stack) {
        return stack.getUseDuration();
    }

    /** 1.12 ItemStack#onPlayerStoppedUsing */
    public static void onPlayerStoppedUsing(ItemStack stack, Level world, LivingEntity user, int count) {
        stack.releaseUsing(world, user, count);
    }

    /** 1.12 Item#onUsingTick(stack, living, count): count = the NPC's use ticks (counting up, as 1.12) */
    public static void onUsingTick(ItemStack stack, LivingEntity user, int count) {
        ((ItemGun) stack.getItem()).onUsingTick(stack, user, count);
    }

    /** 1.12 ItemStack#useItemRightClick(world, player, MAIN_HAND) (the dummy player's own hand is empty, as in 1.12) */
    public static void useItemRightClick(ItemStack stack, Level world, EntityDummyPlayer player) {
        stack.use(world, player, InteractionHand.MAIN_HAND);
    }
}
