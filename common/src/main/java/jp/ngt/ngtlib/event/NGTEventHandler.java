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

package jp.ngt.ngtlib.event;

import jp.ngt.ngtlib.block.BlockUtil;
import jp.ngt.ngtlib.math.NGTMath;
import jp.ngt.ngtlib.protection.ProtectionManager;
import dev.architectury.event.events.common.LifecycleEvent;
import dev.architectury.event.EventResult;
import dev.architectury.event.events.common.InteractionEvent;
import tw.com.c_trec.rtmr.platform.event.PlayerBlockBreakEvents;
import tw.com.c_trec.rtmr.platform.event.UseBlockCallback;
import tw.com.c_trec.rtmr.platform.event.ServerPlayConnectionEvents;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * 1.12 NGTEventHandler (MinecraftForge.EVENT_BUS) on Fabric events.
 * <ul>
 *   <li>WorldTickEvent / ClientTickEvent (TickProcessQueue): NGTCore#preInit / RTMClient (already there).</li>
 *   <li>ClientConnectedToServerEvent: {@link NGTEventHandlerClient}.</li>
 *   <li>EntityInteract / AttackEntityEvent: {@code tw.com.c_trec.rtmr.mixin.NGTPlayerEventsMixin} at the same places as Forge
 *       (Player#interactOn / Player#attack, client after the packet was sent, and server), which the Fabric
 *       entity callbacks are not (they run on the client before the packet, so a key click would never reach the
 *       server).</li>
 * </ul>
 */
public final class NGTEventHandler {
    private NGTEventHandler() {
    }

    public static void register() {
        // onPlayerLoggedIn (PlayerLoggedInEvent, server thread after the player joined)
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> onPlayerLoggedIn());
        // onLoadWorld (WorldEvent.Load; ProtectionManager only acts on the server overworld)
        LifecycleEvent.SERVER_LEVEL_LOAD.register(world -> ProtectionManager.INSTANCE.loadData(world));
        UseBlockCallback.EVENT.register((player, world, hand, hitResult) -> {
            // 1.12 RightClickBlock: event.getItemStack() is the stack of the event's hand
            return onRightClickBlock(player, player.getItemInHand(hand).isEmpty(), hitResult.getLocation())
                    ? InteractionResult.FAIL : InteractionResult.PASS;
        });
        // Architectury LEFT_CLICK_BLOCK = Fabric AttackBlockCallback (interruptFalse -> FAIL, pass -> PASS)
        InteractionEvent.LEFT_CLICK_BLOCK.register((player, hand, pos, direction) ->
                onLeftClickBlock(player) ? EventResult.interruptFalse() : EventResult.pass());
        PlayerBlockBreakEvents.BEFORE.register((world, player, pos, state, blockEntity) ->
                !onPlayerBreakBlock(player, pos.getX(), pos.getY(), pos.getZ()));
    }

    public static void onPlayerLoggedIn() {
        ProtectionManager.INSTANCE.sendDataToClient();
    }

    /** @return true = cancel (only on the server: cancelling on the client would not send the packet) */
    public static boolean onRightClickBlock(Player player, boolean stackEmpty, Vec3 hitVec) {
        //1クリックで2回呼ばれる
        //うち1回はstack=nullなので弾く
        if (stackEmpty) {
            return false;
        }

        try {
            //座標取得はActionがBlockの時にしないとぬるぽ
            int x = NGTMath.floor(hitVec.x);
            int y = NGTMath.floor(hitVec.y);
            int z = NGTMath.floor(hitVec.z);
            if (ProtectionManager.INSTANCE.rightClickBlock(player, x, y, z)) {
                if (!player.level().isClientSide)//Clientでキャンセルするとパケ送られない
                {
                    return true;
                }
            }
        } catch (NullPointerException e) {
            //Sponge鯖でhitVecがnullになる場合がある
            //vec==nullで弾いても解決しないっぽいのでとりあえず握り潰す
            e.printStackTrace();
        }
        return false;
    }

    /**
     * 1.12 LeftClickBlock. Forge passed {@code ForgeHooks.rayTraceEyeHitVec(player, reach + 1)} (null on a miss, which
     * made the handler throw and return) as the hit vector; the same ray trace is made here.
     */
    public static boolean onLeftClickBlock(Player player) {
        Vec3 hitVec = rayTraceEyeHitVec(player, getBlockReachDistance(player) + 1.0D);
        if (hitVec == null) {
            return false;
        }
        int x = NGTMath.floor(hitVec.x);
        int y = NGTMath.floor(hitVec.y);
        int z = NGTMath.floor(hitVec.z);
        if (ProtectionManager.INSTANCE.leftClickBlock(player, x, y, z)) {
            //クリエイティブでは呼ばれない?
            //Client側で破壊されたブロックを再描画
            BlockUtil.markBlockForUpdate(player.level(), x, y, z);
            return true;
        }
        return false;
    }

    /** 1.12 BlockEvent.BreakEvent (server only) */
    public static boolean onPlayerBreakBlock(Player player, int x, int y, int z) {
        //鯖側のみ
        if (ProtectionManager.INSTANCE.leftClickBlock(player, x, y, z)) {
            //Client側で破壊されたブロックを再描画
            BlockUtil.markBlockForUpdate(player.level(), x, y, z);
            return true;
        }
        return false;
    }

    /** 1.12 PlayerInteractEvent.EntityInteract (Player#interactOn) */
    public static boolean onPlayerInteractEntity(Player player, Entity target) {
        return ProtectionManager.INSTANCE.rightClickEntity(player, target);
    }

    /** 1.12 AttackEntityEvent (Player#attackTargetEntityWithCurrentItem) */
    public static boolean onPlayerAttackEntity(Player player, Entity target) {
        return ProtectionManager.INSTANCE.leftClickEntity(player, target);
    }

    /** 1.12 PlayerControllerMP#getBlockReachDistance (client) / Forge REACH_DISTANCE attribute 5.0 (server) */
    private static double getBlockReachDistance(Player player) {
        if (player.level().isClientSide) {
            return player.isCreative() ? 5.0D : 4.5D;
        }
        return 5.0D;
    }

    /** 1.12 ForgeHooks#rayTraceEyeHitVec: World#rayTraceBlocks(eyes, eyes + look * length), null when nothing is hit */
    private static Vec3 rayTraceEyeHitVec(Player player, double length) {
        Vec3 start = player.getEyePosition();
        Vec3 end = start.add(player.getLookAngle().scale(length));
        BlockHitResult hit = player.level().clip(new ClipContext(start, end, ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, player));
        return hit.getType() == HitResult.Type.MISS ? null : hit.getLocation();
    }
}
