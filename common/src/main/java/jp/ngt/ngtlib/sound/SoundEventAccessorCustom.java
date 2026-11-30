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

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.resources.sounds.Sound;
import net.minecraft.client.sounds.WeighedSoundEvents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;

/**
 * port: 1.12 SoundEventAccessor -> 1.20 WeighedSoundEvents (cloneEntry -> getSound(RandomSource))
 */
@Environment(EnvType.CLIENT)
public class SoundEventAccessorCustom extends WeighedSoundEvents {
    private final ResourceLocation location;
    private final Sound sound;

    public SoundEventAccessorCustom(ResourceLocation locationIn) {
        super(locationIn, null);
        this.location = locationIn;
        this.sound = new SoundCustom(locationIn);
        this.addSound(this.sound);
    }

    public Sound cloneEntry() {
        return this.sound;
    }

    @Override
    public Sound getSound(RandomSource random) {
        return this.sound;
    }
}
