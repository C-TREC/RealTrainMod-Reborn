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

package jp.ngt.rtm.sound;

import jp.ngt.ngtlib.io.ResourceLocationCustom;
import net.minecraft.resources.ResourceLocation;
import tw.com.c_trec.rtmr.compat.pack.PackPaths;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.sounds.SoundEvent;

@Deprecated
public class SoundObj {
    private final String name;
    private final ResourceLocation location;
    private SoundEvent sound;

    /**
     * RTMSoundManager.register()からのみ生成
     *
     * @param par1 "domain:name"
     */
    public SoundObj(String par1) {
        this.name = par1;
        String[] sa = par1.split(":");
        this.location = new ResourceLocationCustom(sa[0], sa[1]);
        // port: 1.20 SoundEvent ids must be valid -> PackPaths.toMinecraft (1.12 new SoundEvent(location), variable range)
        this.sound = SoundEvent.createVariableRangeEvent(PackPaths.toMinecraft(this.location));
    }

    /**
     * SoundEventの登録
     */
    public void init() {
        // port: Forge registry -> vanilla registry (only valid during init, like 1.12 RegistryEvent)
        tw.com.c_trec.rtmr.platform.RtmRegistry.register(net.minecraft.core.registries.Registries.SOUND_EVENT, this.sound.getLocation(), this.sound);
    }

    public SoundEvent getSound() {
        return this.sound;
    }

    public String getName() {
        return this.name;
    }

    public ResourceLocation getResourceLocation() {
        return this.location;
    }
}