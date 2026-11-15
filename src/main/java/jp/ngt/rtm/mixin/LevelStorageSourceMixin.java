package jp.ngt.rtm.mixin;

import com.mojang.datafixers.DataFixer;
import com.mojang.serialization.Dynamic;
import jp.ngt.rtm.compat.world.convert.LegacyConverter;
import jp.ngt.rtm.compat.world.convert.LegacyWorld;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.storage.LevelStorageSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.nio.file.Path;

/**
 * Opening a world reads level.dat here (singleplayer and dedicated server): the first time an old Forge world is
 * opened its id table is saved ({@link LegacyWorld}) before 1.20 rewrites level.dat without it. The singleplayer
 * host's player data (level.dat Player) is converted like playerdata files.
 */
@Mixin(LevelStorageSource.class)
public abstract class LevelStorageSourceMixin {
    @Unique
    private static final ThreadLocal<LegacyWorld> RTM_WORLD = new ThreadLocal<>();

    @Inject(method = "readLevelDataTagFixed", at = @At("HEAD"))
    private static void rtm$detectLegacyWorld(Path levelDat, DataFixer fixer, CallbackInfoReturnable<Dynamic<?>> cir) {
        RTM_WORLD.set(LegacyWorld.forRoot(levelDat.getParent()));
    }

    @ModifyArg(method = "readLevelDataTagFixed", index = 1, at = @At(value = "INVOKE", ordinal = 1,
            target = "Lnet/minecraft/util/datafix/DataFixTypes;updateToCurrentVersion(Lcom/mojang/datafixers/DataFixer;Lcom/mojang/serialization/Dynamic;I)Lcom/mojang/serialization/Dynamic;"))
    private static Dynamic<?> rtm$convertHostPlayer(Dynamic<?> player) {
        LegacyWorld w = RTM_WORLD.get();
        RTM_WORLD.remove();
        if (w != null && w.isLegacy() && player.getValue() instanceof CompoundTag tag) {
            LegacyConverter.prePlayer(w, tag);
        }
        return player;
    }
}
