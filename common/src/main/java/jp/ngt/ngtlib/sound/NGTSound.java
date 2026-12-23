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

package jp.ngt.ngtlib.sound;

import jp.ngt.ngtlib.event.TickProcessQueue;
import jp.ngt.ngtlib.util.NGTUtilClient;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.resources.sounds.SoundInstance;

@Environment(EnvType.CLIENT)
public class NGTSound {
    public static void playSound(final SoundInstance sound) {
        TickProcessQueue.getInstance(EnvType.CLIENT).add((world) -> {
            //Packet受診タイミングで鳴らすとConcurrentModificationExceptionになる？のを回避
            // a one-shot sound due while the client stood still is dropped instead of starting together with all the
            // others (SoundEngineState)
            if (!sound.isLooping() && tw.com.c_trec.rtmr.ngtlib.sound.SoundEngineState.dropsOneShot()) {
                return true;
            }
            NGTUtilClient.getMinecraft().getSoundManager().play(sound);
            return true;
        });
    }
}
