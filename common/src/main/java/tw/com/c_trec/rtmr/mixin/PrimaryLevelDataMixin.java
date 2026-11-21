package tw.com.c_trec.rtmr.mixin;

import tw.com.c_trec.rtmr.compat.world.convert.LegacyConverter;
import tw.com.c_trec.rtmr.compat.world.convert.LegacyWorld;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.storage.PrimaryLevelData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/**
 * port (1.20.1): the singleplayer host's player data of an old world (level.dat Player) gets the RTM pre-conversion
 * before vanilla's player data fixers, as the playerdata files do. 1.20.1 hands the raw Player tag to
 * PrimaryLevelData#parse and fixes it there later (1.20.4 fixed it in LevelStorageSource#readLevelDataTagFixed, where
 * the port converted it).
 */
@Mixin(PrimaryLevelData.class)
public abstract class PrimaryLevelDataMixin {
    @ModifyVariable(method = "parse", at = @At("HEAD"), argsOnly = true)
    private static CompoundTag rtm$convertHostPlayer(CompoundTag player) {
        LegacyWorld w = LegacyWorld.READING_LEVEL_DAT.get();
        if (player != null && w != null && w.isLegacy()) {
            LegacyConverter.prePlayer(w, player);
        }
        return player;
    }
}
