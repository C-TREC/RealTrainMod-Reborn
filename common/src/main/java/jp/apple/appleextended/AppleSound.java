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

package jp.apple.appleextended;

import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;

/** port: the Forge sound event registry event -> registered from AppleLib#onInitialize */
public class AppleSound {

    public static final SoundEvent ATS_CHIME =
            SoundEvent.createVariableRangeEvent(new ResourceLocation("rtm", "ats.chime"));

    public static void registerSounds() {
        tw.com.c_trec.rtmr.platform.RtmRegistry.register(net.minecraft.core.registries.Registries.SOUND_EVENT, ATS_CHIME.getLocation(), ATS_CHIME);
    }
}
