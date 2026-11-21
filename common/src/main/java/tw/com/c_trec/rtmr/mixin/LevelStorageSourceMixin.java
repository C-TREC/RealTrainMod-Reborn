package tw.com.c_trec.rtmr.mixin;

import com.mojang.datafixers.DataFixer;
import tw.com.c_trec.rtmr.compat.world.convert.LegacyWorld;
import net.minecraft.world.level.storage.LevelStorageSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.nio.file.Path;
import java.util.function.BiFunction;

/**
 * Opening a world reads level.dat here (singleplayer and dedicated server): the first time an old Forge world is
 * opened its id table is saved ({@link LegacyWorld}) before 1.20 rewrites level.dat without it. The singleplayer
 * host's player data (level.dat Player) is converted like playerdata files ({@link PrimaryLevelDataMixin}).
 * port (1.20.1): level.dat is read through {@code readLevelData(LevelDirectory, reader)} (1.20.4:
 * readLevelDataTagFixed); the world being read is kept for PrimaryLevelData#parse, which gets the Player tag.
 */
@Mixin(LevelStorageSource.class)
public abstract class LevelStorageSourceMixin {
    @Inject(method = "readLevelData", at = @At("HEAD"))
    private <T> void rtm$detectLegacyWorld(LevelStorageSource.LevelDirectory dir, BiFunction<Path, DataFixer, T> reader,
                                          CallbackInfoReturnable<T> cir) {
        LegacyWorld.READING_LEVEL_DAT.set(LegacyWorld.forRoot(dir.path()));
    }

    @Inject(method = "readLevelData", at = @At("RETURN"))
    private <T> void rtm$readLevelDataDone(LevelStorageSource.LevelDirectory dir, BiFunction<Path, DataFixer, T> reader,
                                          CallbackInfoReturnable<T> cir) {
        LegacyWorld.READING_LEVEL_DAT.remove();
    }
}
