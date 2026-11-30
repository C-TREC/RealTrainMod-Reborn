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
import net.minecraft.client.resources.sounds.AbstractSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.resources.sounds.TickableSoundInstance;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.client.sounds.WeighedSoundEvents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundSource;

/**
 * port: 1.12 MovingSound -> 1.20 AbstractSoundInstance + TickableSoundInstance (AbstractTickableSoundInstance has a
 * protected final stop(), which would clash with the public 1.12 {@link #stop()}).
 * <ul>
 *   <li>repeat / repeatDelay / attenuationType / xPosF.. / donePlaying -> looping / delay / attenuation / x.. /
 *       {@link #donePlaying}; update() -> {@link #tick()} (both names kept).</li>
 *   <li>createAccessor -> {@link #resolve}: a sound that is no sounds.json event is played straight from the file
 *       ({@link SoundEventAccessorCustom}); 1.20 would otherwise refuse an unknown event.</li>
 *   <li>The location given to Minecraft is the raw RTM name through {@link PackPaths#toMinecraft}
 *       (sounds.json event names are sanitized the same way by RTMPackResources).</li>
 * </ul>
 */
@Environment(EnvType.CLIENT)
public class MovingSoundCustom extends AbstractSoundInstance implements TickableSoundInstance {
    private final String soundName;
    /** 1.12 MovingSound#getSoundLocation (the raw "domain:path" name) */
    private final ResourceLocation rawLocation;
    private float prevVolume = -2.0F;
    private float prevPitch = -2.0F;
    private boolean isMCSound;
    private WeighedSoundEvents seAccessor;
    private float soundRangeOverride = -1.0F;
    protected boolean donePlaying;

    public MovingSoundCustom(String sound, boolean repeat) {
        super(getMCLocation(sound), SoundSource.MASTER, SoundInstance.createUnseededRandom());
        this.soundName = sound;
        this.rawLocation = new ResourceLocationCustom(sound);
        this.looping = repeat;
        this.delay = 0;
        this.attenuation = Attenuation.LINEAR;
        this.isMCSound = this.checkMCSound(sound);
    }

    private boolean checkMCSound(String sound) {
        // port: 1.12 new ResourceLocation(sound) never threw
        ResourceLocation rl = ResourceLocation.tryParse(sound);
        return rl != null && BuiltInRegistries.SOUND_EVENT.containsKey(rl);
    }

    /**
     * 1.12 MovingSound#update
     */
    public void update() {
        if (this.prevVolume >= -1.0F) {
            this.volume = this.prevVolume;
            this.prevVolume = -2.0F;
        }

        if (this.prevPitch >= -1.0F) {
            this.pitch = this.prevPitch;
            this.prevPitch = -2.0F;
        }
    }

    @Override
    public final void tick() {
        this.update();
    }

    @Override
    public boolean isStopped() {
        return this.donePlaying;
    }

    /**
     * 1.12 ITickableSound#isDonePlaying
     */
    public boolean isDonePlaying() {
        return this.donePlaying;
    }

    public void stop() {
        this.donePlaying = true;
    }

    public void setVolume(float par1) {
        this.prevVolume = par1 < 0.0F ? 0.0F : par1;
    }

    public void setPitch(float par1) {
        this.prevPitch = par1 < 0.0F ? 0.0F : par1;
    }

    public void setVolumeRaw(float par1) {
        this.prevVolume = par1 < 0.0F ? 0.0F : par1;
    }

    /**
     * Note (1.12 behavior kept): the value is stored but never read.
     */
    public void setSoundRange(float range) {
        this.soundRangeOverride = range;
    }

    @Override
    public float getVolume() {
        return this.volume;
    }

    /**
     * 1.12 MovingSound#getSoundLocation
     */
    public ResourceLocation getSoundLocation() {
        return this.rawLocation;
    }

    /**
     * port: 1.12 createAccessor(SoundHandler)
     */
    @Override
    public WeighedSoundEvents resolve(SoundManager handler) {
        if (this.isMCSound) {
            return super.resolve(handler);
        }

        this.seAccessor = super.resolve(handler);
        if (this.seAccessor == null) {
            this.seAccessor = new SoundEventAccessorCustom(new ResourceLocationCustom(this.soundName));
        }
        this.sound = this.seAccessor.getSound(this.random);
        return this.seAccessor;
    }

    /**
     * port: 1.12 used SoundEvent.REGISTRY("minecraft:" + sound) when registered, else a dummy event named
     * ResourceLocationCustom(sound); both end up as the (lower-cased) "domain:path" of the sound name.
     */
    private static ResourceLocation getMCLocation(String sound) {
        return PackPaths.toMinecraft(new ResourceLocationCustom(sound));
    }
}
