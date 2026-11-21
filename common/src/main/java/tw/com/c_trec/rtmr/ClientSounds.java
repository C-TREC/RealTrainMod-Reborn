package tw.com.c_trec.rtmr;

import jp.ngt.rtm.ClientProxy;

import jp.apple.appleextended.config.AppleConfig;
import jp.apple.appleextended.train.render.TrainBodySway;
import jp.ngt.ngtlib.sound.MovingSoundCustom;
import jp.ngt.ngtlib.util.NGTUtilClient;
import jp.ngt.rtm.entity.train.EntityBogie;
import jp.ngt.rtm.entity.train.EntityTrainBase;
import jp.ngt.rtm.entity.vehicle.EntityVehicleBase;
import jp.ngt.rtm.entity.vehicle.IUpdateVehicle;
import jp.ngt.rtm.sound.MovingSoundMaker;
import jp.ngt.rtm.sound.SoundUpdaterTrain;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.entity.BlockEntity;

/**
 * port: the client sound half of 1.12 ClientProxy (getSoundUpdater / playSound through MovingSoundMaker and
 * NGTSound), kept apart from ClientProxy so that the proxy does not link the sound classes eagerly.
 */
@Environment(EnvType.CLIENT)
public final class ClientSounds {
    private ClientSounds() {
    }

    public static IUpdateVehicle getSoundUpdater(EntityVehicleBase vehicle) {
        if (vehicle instanceof EntityTrainBase) {
            return new SoundUpdaterTrain(NGTUtilClient.getMinecraft().getSoundManager(), (EntityTrainBase) vehicle);
        } else if (vehicle instanceof jp.ngt.rtm.entity.vehicle.EntityVehicle) {
            return new jp.ngt.rtm.sound.SoundUpdaterVehicle<>(NGTUtilClient.getMinecraft().getSoundManager(), (jp.ngt.rtm.entity.vehicle.EntityVehicle) vehicle);
        }
        return null;
    }

    public static void playSound(Entity entity, String sound, float vol, float pitch) {
        if (entity instanceof EntityBogie && isJointSound(sound)) {
            TrainBodySway.onJoint((EntityBogie) entity);
        }
        MovingSoundCustom ms = MovingSoundMaker.create(entity, sound, false);
        if (ms != null) {
            ms.setSoundRange(AppleConfig.hornSoundRange);
            ClientProxy.playSound(ms, vol, pitch);
        }
    }

    public static void playSound(BlockEntity entity, String sound, float vol, float pitch) {
        MovingSoundCustom ms = MovingSoundMaker.create(entity, sound, false);
        if (ms != null) {
            ClientProxy.playSound(ms, vol, pitch);
        }
    }

    private static boolean isJointSound(String sound) {
        return "rtm:sounds/train/joint.ogg".equals(sound)
                || "rtm:sounds/train/joint_reverb.ogg".equals(sound);
    }
}
