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
        // dev-only: -PrtmNettest
        tw.com.c_trec.rtmr.devtest.SelfTestChain.add("nettest", Boolean.getBoolean("rtm.nettest"), tw.com.c_trec.rtmr.NetServerSelfTest.class, tw.com.c_trec.rtmr.NetServerSelfTest::register);
        // dev-only: -PrtmMinitest
        tw.com.c_trec.rtmr.devtest.SelfTestChain.add("minitest", Boolean.getBoolean("rtm.minitest"), tw.com.c_trec.rtmr.MiniTagsServerSelfTest.class, tw.com.c_trec.rtmr.MiniTagsServerSelfTest::register);
        // dev-only: -PrtmSurvivaltest
        tw.com.c_trec.rtmr.devtest.SelfTestChain.add("survivaltest", Boolean.getBoolean("rtm.survivaltest"), tw.com.c_trec.rtmr.SurvivalServerSelfTest.class, tw.com.c_trec.rtmr.SurvivalServerSelfTest::register);
        // dev-only: -PrtmFlattentest (item flattening)
        tw.com.c_trec.rtmr.devtest.SelfTestChain.add("flattentest", Boolean.getBoolean("rtm.flattentest"), tw.com.c_trec.rtmr.item.flattening.FlatteningServerSelfTest.class, tw.com.c_trec.rtmr.item.flattening.FlatteningServerSelfTest::register);
        // dev-only: -PrtmTmhookstest (add-on extension points for TrainMaintenance)
        tw.com.c_trec.rtmr.devtest.SelfTestChain.add("tmhookstest", Boolean.getBoolean("rtm.tmhookstest"), tw.com.c_trec.rtmr.TmHooksServerSelfTest.class, tw.com.c_trec.rtmr.TmHooksServerSelfTest::register);
        // dev-only: -PrtmRaillayertest (add-on rail layer for TrainMaintenance)
        tw.com.c_trec.rtmr.devtest.SelfTestChain.add("raillayertest", Boolean.getBoolean("rtm.raillayertest"), tw.com.c_trec.rtmr.RailLayerServerSelfTest.class, tw.com.c_trec.rtmr.RailLayerServerSelfTest::register);
        // dev-only: -PrtmSectest
        tw.com.c_trec.rtmr.devtest.SelfTestChain.add("sectest", Boolean.getBoolean("rtm.sectest"), tw.com.c_trec.rtmr.SecurityServerSelfTest.class, tw.com.c_trec.rtmr.SecurityServerSelfTest::register);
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
