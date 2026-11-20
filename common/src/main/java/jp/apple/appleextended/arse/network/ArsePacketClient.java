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

package jp.apple.appleextended.arse.network;

import jp.ngt.ngtlib.util.NGTUtil;
import jp.ngt.rtm.compat.legacy.ForgeEntityData;
import jp.ngt.rtm.entity.train.EntityTrainBase;
import jp.ngt.rtm.mixin.client.SoundEngineAccessor;
import jp.ngt.rtm.mixin.client.SoundManagerAccessor;
import jp.ngt.rtm.sound.MovingSoundEntity;
import jp.ngt.rtm.sound.MovingSoundMaker;
import jp.ngt.rtm.sound.MovingSoundTrain;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.world.entity.Entity;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;

/** 1.12 PacketArsePlaySound.Handler#handleClient / #stopTrainSound (@SideOnly(CLIENT) methods) */
@Environment(EnvType.CLIENT)
public final class ArsePacketClient {
    private static Field soundEntityField;

    private ArsePacketClient() {
    }

    static void handlePlaySound(final PacketArsePlaySound message) {
        // 1.12 Minecraft#addScheduledTask
        Minecraft.getInstance().execute(() -> {
            Entity entity = NGTUtil.getClientWorld().getEntity(message.getEntityId());
            if (entity instanceof EntityTrainBase) {
                EntityTrainBase train = (EntityTrainBase) entity;

                ForgeEntityData.get(train).putString("arse_sound", message.getSoundName());

                if (message.getSoundName() == null || message.getSoundName().isEmpty() || message.getSoundName().equals("none")) {
                    stopTrainSound(train);
                    return;
                }

                try {
                    SoundInstance rtmSound = MovingSoundMaker.create(train, ArseSoundNames.toCurrent(message.getSoundName()),
                            message.isLoop());
                    if (rtmSound != null) {
                        Minecraft.getInstance().getSoundManager().play(rtmSound);
                    }
                } catch (Exception e) {
                    e.printStackTrace();
                }
            }
        });
    }

    /**
     * 1.12: every playing MovingSoundTrain of this train (incl. the train's own running sounds) gets donePlaying = true;
     * read through SoundHandler.sndManager.playingSounds by reflection, all sounds stopped when that failed.
     */
    private static void stopTrainSound(EntityTrainBase train) {
        Minecraft mc = Minecraft.getInstance();
        try {
            List<SoundInstance> playing = new ArrayList<>(((SoundEngineAccessor) ((SoundManagerAccessor) mc.getSoundManager())
                    .rtm$getSoundEngine()).rtm$getInstanceToChannel().keySet());

            for (SoundInstance sound : playing) {
                if (sound instanceof MovingSoundTrain) {
                    MovingSoundTrain mst = (MovingSoundTrain) sound;

                    Entity soundEntity = getSoundEntity(mst);

                    if (soundEntity != null && soundEntity.getId() == train.getId()) {

                        mst.stop(); // 1.12 donePlaying = true
                        System.out
                                .println("[ARSE] Force Stopped active sound for train ID: " + train.getId());
                    }
                }
            }
        } catch (Exception e) {
            System.err.println("[ARSE] Failed to stop sound via reflection: " + e.getMessage());

            mc.getSoundManager().stop();
        }
    }

    /** 1.12 ReflectionHelper.getPrivateValue(MovingSoundEntity.class, mst, "entity") (an RTM field: not remapped) */
    private static Entity getSoundEntity(MovingSoundEntity sound) throws ReflectiveOperationException {
        Field f = soundEntityField;
        if (f == null) {
            f = MovingSoundEntity.class.getDeclaredField("entity");
            f.setAccessible(true);
            soundEntityField = f;
        }
        return (Entity) f.get(sound);
    }
}
