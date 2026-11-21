package tw.com.c_trec.rtmr.mcte.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.datafixers.DataFixer;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.Dynamic;
import tw.com.c_trec.rtmr.compat.world.convert.LegacyWorldGenerators;
import net.minecraft.world.level.levelgen.WorldGenSettings;
import net.minecraft.world.level.storage.LevelStorageSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import java.nio.file.Path;

/**
 * old level.dat with generatorName "pictorial" / "script" -> the MCTE generator ({@link LegacyWorldGenerators}).
 * port (1.20.1): the level.dat reader of {@code LevelStorageSource#getLevelData} (lambda {@code method_29582}, given the
 * file path) fixes the Data tag and hands it to {@code readWorldGenSettings}; the generator is put in before that, on
 * the same fixed tag that 1.20.4's {@code readLevelDataTagFixed} returned.
 */
@Mixin(LevelStorageSource.class)
public abstract class LevelStorageSourceGeneratorMixin {
    @WrapOperation(method = "method_29582", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/storage/LevelStorageSource;readWorldGenSettings(Lcom/mojang/serialization/Dynamic;Lcom/mojang/datafixers/DataFixer;I)Lcom/mojang/serialization/DataResult;"))
    private static DataResult<WorldGenSettings> mcte$legacyWorldType(Dynamic<?> fixed, DataFixer fixer, int version,
                                                                     Operation<DataResult<WorldGenSettings>> original,
                                                                     @Local(argsOnly = true) Path levelDat) {
        LegacyWorldGenerators.applyToFixedLevelData(levelDat, fixed);
        return original.call(fixed, fixer, version);
    }
}
