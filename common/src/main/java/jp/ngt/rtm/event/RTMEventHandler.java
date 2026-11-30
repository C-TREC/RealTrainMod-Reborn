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

package jp.ngt.rtm.event;

import jp.ngt.rtm.RTMConfig;
import jp.ngt.rtm.entity.util.CollisionHelper;
import jp.ngt.rtm.sound.SpeakerSounds;
import tw.com.c_trec.rtmr.platform.event.ServerPlayConnectionEvents;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ambient.Bat;
import net.minecraft.world.phys.AABB;

import java.util.List;

/**
 * 1.12 RTMEventHandler (MinecraftForge.EVENT_BUS) on Fabric events / mixins:
 * <ul>
 *   <li>EntityJoinWorldEvent (delete bat): {@code tw.com.c_trec.rtmr.mixin.EntityJoinMixin}</li>
 *   <li>GetCollisionBoxesEvent (collisionParts): {@code tw.com.c_trec.rtmr.mixin.CollisionPartsMixin}</li>
 * </ul>
 */
public final class RTMEventHandler {
    private RTMEventHandler() {
    }

    /** onServerConnectionFromClient and onLoadWorld are registered in RTMCore#onInitialize */
    public static void register() {
        // onPlayerLoggedIn
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> onPlayerLoggedIn(handler.player));
        // dev-only: -PrtmNettest, -PrtmMinitest, -PrtmSurvivaltest, -PrtmFlattentest, -PrtmTmhookstest, -PrtmRaillayertest, -PrtmSectest
        tw.com.c_trec.rtmr.devtest.DevHooks.site("events.server");
    }

    public static void onPlayerLoggedIn(net.minecraft.server.level.ServerPlayer player) {
        jp.ngt.rtm.block.decoration.DecorationStore.INSTANCE.loadModels(player.level());
        SpeakerSounds.getInstance(true).syncSoundList();
    }

    /** onEntitySpawn (EntityJoinWorldEvent): true = cancel */
    public static boolean onEntitySpawn(Entity entity) {
        if (entity instanceof Bat) {
            if (RTMConfig.deleteBat) {
                return true;
            }
        }
        return false;
    }

    /** onCollison (GetCollisionBoxesEvent) */
    public static void onCollison(Entity entity, AABB aabb, List<AABB> collisionBoxes) {
        CollisionHelper.INSTANCE.onCollison(entity, aabb, collisionBoxes);
    }
}
