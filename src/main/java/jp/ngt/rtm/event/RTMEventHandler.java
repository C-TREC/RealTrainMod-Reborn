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

package jp.ngt.rtm.event;

import jp.ngt.rtm.RTMConfig;
import jp.ngt.rtm.entity.util.CollisionHelper;
import jp.ngt.rtm.sound.SpeakerSounds;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ambient.Bat;
import net.minecraft.world.phys.AABB;

import java.util.List;

/**
 * 1.12 RTMEventHandler (MinecraftForge.EVENT_BUS) on Fabric events / mixins:
 * <ul>
 *   <li>EntityJoinWorldEvent (delete bat): {@code jp.ngt.rtm.mixin.EntityJoinMixin}</li>
 *   <li>GetCollisionBoxesEvent (collisionParts): {@code jp.ngt.rtm.mixin.CollisionPartsMixin}</li>
 * </ul>
 */
public final class RTMEventHandler {
    private RTMEventHandler() {
    }

    /** onServerConnectionFromClient and onLoadWorld are registered in RTMCore#onInitialize */
    public static void register() {
        // onPlayerLoggedIn
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> onPlayerLoggedIn(handler.player));
        // dev-only: -PrtmNettest
        if (Boolean.getBoolean("rtm.nettest")) {
            jp.ngt.rtm.NetServerSelfTest.register();
        }
        // dev-only: -PrtmMinitest
        if (Boolean.getBoolean("rtm.minitest")) {
            jp.ngt.rtm.MiniTagsServerSelfTest.register();
        }
        // dev-only: -PrtmSurvivaltest
        if (Boolean.getBoolean("rtm.survivaltest")) {
            jp.ngt.rtm.SurvivalServerSelfTest.register();
        }
        // dev-only: -PrtmSectest
        if (Boolean.getBoolean("rtm.sectest")) {
            jp.ngt.rtm.SecurityServerSelfTest.register();
        }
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
