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

package jp.apple.appleextended.train;

import jp.apple.appleextended.config.AppleConfig;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.resources.sounds.SoundInstance;

/**
 * Mutes RTM's standard joint sounds / notch (lever) sound when disabled in the config.
 * 1.12: PlaySoundEvent (posted for every sound about to play, name = path of the sound location) ->
 * setResultSound(null). port: mixin tw.com.c_trec.rtmr.appleextended.mixin.SoundEnginePlayMixin at SoundEngine#play
 * (where queued / delayed sounds end up too, as 1.12 SoundManager#playSound).
 */
@Environment(EnvType.CLIENT)
public class SoundBlocker {
    /** dev self test: sounds blocked so far */
    public static int blockedCount;

    /** @return true when the sound must not play */
    public static boolean onPlaySound(SoundInstance sound) {
        if (sound == null) return false;
        String soundName = sound.getLocation().getPath();

        if (!AppleConfig.enableJointSound) {
            if (soundName.contains("sounds/train/joint") || soundName.contains("sounds/train/joint_reverb")) {
                ++blockedCount;
                return true;
            }
        }

        if (!AppleConfig.enableNotchSound) {
            if (soundName.contains("sounds/train/lever")) {
                ++blockedCount;
                return true;
            }
        }
        return false;
    }
}
