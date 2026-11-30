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

/*
^_^かす
 */
package jp.apple.appleextended.train;

import jp.ngt.ngtlib.io.NGTLog;
import jp.ngt.rtm.entity.train.EntityTrainBase;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import tw.com.c_trec.rtmr.platform.client.ClientEntityEvents;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.entity.Entity;

import java.lang.reflect.Field;
import java.util.HashMap;
import java.util.Map;

/**
 * port: was in ARTPE (registered by ARTPECore#preInit); kept when the AppleLibs blocks were removed.
 * 1.12: subscribed to EntityJoinWorldEvent (client worlds only). port: Fabric ClientEntityEvents.ENTITY_LOAD (an entity
 * added to the client level). MovingSoundMaker.NAME_COMPATIBLE_MAP is RTM's own private field, read by reflection as in
 * 1.12 (RTM names are not remapped).
 */
@Environment(EnvType.CLIENT)
public class SoundGuard {
    public SoundGuard() {
    }

    public static void register() {
        SoundGuard guard = new SoundGuard();
        ClientEntityEvents.ENTITY_LOAD.register(guard::onEntityJoin);
    }

    public void onEntityJoin(Entity entity, ClientLevel world) {
        if (!world.isClientSide)
            return;
        if (!(entity instanceof EntityTrainBase))
            return;

        try {
            EntityTrainBase train = (EntityTrainBase) entity;
            try {
                if ("no_name".equals(train.getResourceState().getResourceName())) {
                    train.getResourceState().setResourceName("Root.Train.Kiha600");
                    NGTLog.debug("[SoundGuard] Renamed no_name to Root.Train.Kiha600 to avoid NPE");
                }
            } catch (Throwable t) {
                NGTLog.debug("[SoundGuard] Failed to inspect or rename resource name: %s", t.getMessage());
            }

            try {
                Class<?> c = Class.forName("jp.ngt.rtm.sound.MovingSoundMaker");
                Field f = c.getDeclaredField("NAME_COMPATIBLE_MAP");
                f.setAccessible(true);
                @SuppressWarnings("unchecked")
                Map<String, Map<String, String>> nameMap = (Map<String, Map<String, String>>) f.get(null);
                if (nameMap != null) {
                    if (!nameMap.containsKey("rtm")) {
                        nameMap.put("rtm", new HashMap<>());
                        NGTLog.debug("[SoundGuard] Inserted empty map for domain 'rtm' to prevent NPE");
                    }
                }
            } catch (Throwable t) {
                NGTLog.debug("[SoundGuard] Reflection failed: %s", t.getMessage());
            }
        } catch (Throwable e) {
            NGTLog.debug("[SoundGuard] Unexpected error: %s", e.getMessage());
        }
    }
}
// u~n^_^
