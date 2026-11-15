package jp.ngt.rtm.mixin.client;

import net.minecraft.client.sounds.SoundEngine;
import net.minecraft.client.sounds.SoundManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** sound probe (jp.ngt.rtm.client.bench.SoundProbe); 1.12 SoundHandler.sndManager (AppleExtended ARSE read it by reflection) */
@Mixin(SoundManager.class)
public interface SoundManagerAccessor {
    @Accessor("soundEngine")
    SoundEngine rtm$getSoundEngine();
}
