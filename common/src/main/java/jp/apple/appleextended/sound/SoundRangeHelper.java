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

package jp.apple.appleextended.sound;

import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.player.Player;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;

@Environment(EnvType.CLIENT)
public final class SoundRangeHelper {

    private SoundRangeHelper() {
    }

    public static float calcVolume(float baseVolume, float soundRange,
                                   float x, float y, float z) {
        Player player = Minecraft.getInstance().player;
        if (player == null) return baseVolume;

        float dx = (float) player.getX() - x;
        float dy = (float) player.getY() - y;
        float dz = (float) player.getZ() - z;
        float dist = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);

        if (dist >= soundRange) return 0.0F;

        float defaultRange = 16.0F;

        if (soundRange >= defaultRange) {

            if (dist <= defaultRange) {
                return baseVolume;
            }
            return baseVolume * (soundRange - dist) / (soundRange - defaultRange);
        } else {


            return baseVolume * (soundRange - dist) / soundRange;
        }
    }
}