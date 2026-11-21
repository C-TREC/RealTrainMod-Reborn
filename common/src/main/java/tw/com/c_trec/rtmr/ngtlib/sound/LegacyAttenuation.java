package tw.com.c_trec.rtmr.ngtlib.sound;

import jp.ngt.ngtlib.sound.MovingSoundCustom;

import tw.com.c_trec.rtmr.compat.pack.RTMPackResources;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.resources.sounds.Sound;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.Set;

/**
 * port: 1.12 distance attenuation of RTM sounds for multi-channel (stereo) files.
 * <p>
 * 1.12 (paulscode SoundSystem, LibraryLWJGLOpenAL, ATTENUATION_LINEAR): the distance gain is computed in software,
 * {@code gain = clamp(1 - distance / distOrRoll, 0, 1)} with {@code distOrRoll = 16 * max(volume, 1)} fixed at start,
 * and written as {@code AL_GAIN = gain * clampedVolume} whenever the source or the listener moves; OpenAL's own
 * attenuation is off (AL_ROLLOFF_FACTOR 0). Because it is plain AL_GAIN it works for every file, stereo included.
 * <p>
 * 1.20.4 (com.mojang.blaze3d.audio.Channel#linearAttenuation) hands the same curve to OpenAL instead
 * (AL_LINEAR_DISTANCE, AL_MAX_DISTANCE = the same distance, rolloff 1, reference 0). OpenAL Soft applies distance
 * attenuation and panning only to MONO buffers (AL_SOURCE_SPATIALIZE_SOFT = AUTO), so a stereo file plays at the same
 * loudness at any distance. Most RTM add-on sounds are stereo (station music, platform doors, announcements, many
 * train sounds), so on 1.20 they lost the sense of distance.
 * <p>
 * Here the 1.12 software gain is applied to the AL_GAIN of RTM sounds whose buffer has more than one channel. Mono
 * buffers are left to OpenAL: its linear model with reference 0 is the same curve ({@code 1 - d / max}), and 1.12 also
 * let OpenAL pan mono sources. Stereo stays unpanned, as in 1.12. All calls run on the sound engine thread (channel
 * commands and the listener update are both executed by SoundEngineExecutor).
 */
@Environment(EnvType.CLIENT)
public final class LegacyAttenuation {
    /** implemented by ChannelLegacyAttenuationMixin */
    public interface ChannelExt {
        /** 1.12 distOrRoll of this source (maxDist > 0); called once after the channel setup */
        void rtm$enableLegacyAttenuation(float maxDist);

        void rtm$listenerMoved();

        /** -1 when the 1.12 software attenuation is not active on this channel, else the distance gain in use */
        float rtm$legacyGain();

        int rtm$channelCount();

        /** the OpenAL source name (sound probe) */
        int rtm$source();

        /** last volume set by the engine (SoundEngine#calculateVolume) */
        float rtm$engineVolume();
    }

    /** implemented by SoundEngineLegacyAttenuationMixin (sound probe) */
    public interface EngineExt {
        java.util.Map<SoundInstance, net.minecraft.client.sounds.ChannelAccess.ChannelHandle> rtm$instanceToChannel();
    }

    /** A/B switch for listening tests: -Drtm.sound.noLegacyAttenuation=true restores the plain 1.20 behaviour */
    public static final boolean ENABLED = !Boolean.getBoolean("rtm.sound.noLegacyAttenuation");

    private static final Set<ChannelExt> ACTIVE = new LinkedHashSet<>();
    private static Vec3 listener = Vec3.ZERO;

    private LegacyAttenuation() {
    }

    /**
     * Sounds that got 1.12 treatment: everything RTM plays itself ({@link MovingSoundCustom}: trains, machines,
     * speakers, doors, scripts) and vanilla sound instances whose file comes from an RTM namespace (pack sound events
     * played through World#playSound, rtm:block.metal ...).
     */
    public static boolean isRtmSound(SoundInstance sound) {
        if (sound instanceof MovingSoundCustom) {
            return true;
        }
        Sound s = sound.getSound();
        if (s == null) {
            return false;
        }
        String ns = s.getLocation().getNamespace();
        return "rtm".equals(ns) || "mcte".equals(ns) || "ngtlib".equals(ns) || RTMPackResources.isAddonNamespace(ns);
    }

    /** paulscode Source#calculateGain for ATTENUATION_LINEAR */
    public static float gain(double distance, float maxDist) {
        float d = (float) distance;
        float gain;
        if (d <= 0.0F) {
            gain = 1.0F;
        } else if (d >= maxDist) {
            gain = 0.0F;
        } else {
            gain = 1.0F - d / maxDist;
        }
        return gain > 1.0F ? 1.0F : (gain < 0.0F ? 0.0F : gain);
    }

    public static Vec3 listenerPosition() {
        return listener;
    }

    public static void register(ChannelExt channel) {
        ACTIVE.add(channel);
    }

    public static void unregister(ChannelExt channel) {
        ACTIVE.remove(channel);
    }

    /** 1.12 Library#setListenerPosition -> Source#listenerMoved for every source */
    public static void onListenerMoved(Vec3 position) {
        listener = position;
        if (ACTIVE.isEmpty()) {
            return;
        }
        for (ChannelExt channel : new ArrayList<>(ACTIVE)) {
            channel.rtm$listenerMoved();
        }
    }
}
