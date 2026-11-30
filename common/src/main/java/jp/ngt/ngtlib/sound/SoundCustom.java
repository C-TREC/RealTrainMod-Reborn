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

import jp.ngt.ngtlib.io.ResourceLocationCustom;
import tw.com.c_trec.rtmr.compat.pack.PackPaths;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.resources.sounds.Sound;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.valueproviders.ConstantFloat;

/**
 * A sound played straight from an ogg file (no sounds.json entry).
 * port: 1.12 Sound(String, volume, pitch, weight, type, streaming) -> 1.20 Sound(String, SampledFloat volume,
 * SampledFloat pitch, weight, type, stream, preload, attenuationDistance) with the 1.12 implicit values
 * (no preload, attenuation distance 16). 1.12 getSoundAsOggLocation fed the sound system directly; on 1.20 the
 * engine loads {@link #getPath()}, which is the same file translated through {@link PackPaths#toMinecraft}.
 */
@Environment(EnvType.CLIENT)
public class SoundCustom extends Sound {
    private static final int DEFAULT_ATTENUATION_DISTANCE = 16;

    private final ResourceLocation location;

    @Deprecated
    public SoundCustom(Sound oldSound, ResourceLocation par2) {
        super(oldSound.getLocation().toString(), oldSound.getVolume(), oldSound.getPitch(), oldSound.getWeight(),
                oldSound.getType(), oldSound.shouldStream(), oldSound.shouldPreload(), oldSound.getAttenuationDistance());
        this.location = par2;
    }

    public SoundCustom(ResourceLocation src) {
        super(PackPaths.toMinecraft(src).toString(), ConstantFloat.of(1.0F), ConstantFloat.of(1.0F), 1, Type.FILE, false, false,
                DEFAULT_ATTENUATION_DISTANCE);//weight:ランダム再生に使う?
        this.location = src;
    }

    public ResourceLocation getSoundLocation() {
        return this.location;
    }

    public ResourceLocation getSoundAsOggLocation() {
        if (this.location.getPath().contains("ogg")) {
            return this.location;
        } else {
            String path = this.location.getPath().replace('.', '/');
            return new ResourceLocationCustom(this.location.getNamespace(), "sounds/" + path + ".ogg");
        }
    }

    /**
     * port: the file the 1.20 sound engine loads (1.12: getSoundAsOggLocation through the sound system)
     */
    @Override
    public ResourceLocation getPath() {
        return PackPaths.toMinecraft(this.getSoundAsOggLocation());
    }
}
