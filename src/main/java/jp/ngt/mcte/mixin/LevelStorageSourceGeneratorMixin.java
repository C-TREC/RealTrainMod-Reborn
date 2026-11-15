package jp.ngt.mcte.mixin;

import com.mojang.datafixers.DataFixer;
import com.mojang.serialization.Dynamic;
import jp.ngt.rtm.compat.world.convert.LegacyWorldGenerators;
import net.minecraft.world.level.storage.LevelStorageSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.nio.file.Path;

/** old level.dat with generatorName "pictorial" / "script" -> the MCTE generator ({@link LegacyWorldGenerators}) */
@Mixin(LevelStorageSource.class)
public abstract class LevelStorageSourceGeneratorMixin {
    @Inject(method = "readLevelDataTagFixed", at = @At("RETURN"))
    private static void mcte$legacyWorldType(Path levelDat, DataFixer fixer, CallbackInfoReturnable<Dynamic<?>> cir) {
        LegacyWorldGenerators.applyToFixedLevelData(levelDat, cir.getReturnValue());
    }
}
