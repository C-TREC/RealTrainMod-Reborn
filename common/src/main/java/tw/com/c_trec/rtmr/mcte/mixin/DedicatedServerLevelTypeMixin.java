package tw.com.c_trec.rtmr.mcte.mixin;

import jp.ngt.mcte.MCTE;
import net.minecraft.core.Registry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.levelgen.WorldDimensions;
import net.minecraft.world.level.levelgen.presets.WorldPreset;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Locale;

/**
 * server.properties {@code level-type=pictorial} / {@code script} (1.12: WorldType.parseWorldType, any case) for new
 * worlds. 1.20 reads level-type as a world preset id ("pictorial" = minecraft:pictorial, which does not exist);
 * {@code mcte:pictorial} works without this. 1.12's generator-settings (path of a settings file) cannot be given:
 * 1.20 parses generator-settings as JSON; put the settings in the world's mcte folder instead (1.12 used that folder
 * first as well).
 */
@Mixin(targets = "net.minecraft.server.dedicated.DedicatedServerProperties$WorldDimensionData")
public abstract class DedicatedServerLevelTypeMixin {
    @Shadow
    @Final
    private String levelType;

    @Inject(method = "create", at = @At("HEAD"), cancellable = true)
    private void mcte$legacyLevelType(RegistryAccess access, CallbackInfoReturnable<WorldDimensions> cir) {
        String t = this.levelType == null ? "" : this.levelType.toLowerCase(Locale.ROOT);
        if (t.equals("pictorial") || t.equals("script")) {
            Registry<WorldPreset> registry = access.registryOrThrow(Registries.WORLD_PRESET);
            registry.getHolder(ResourceKey.create(Registries.WORLD_PRESET, new ResourceLocation(MCTE.MODID, t)))
                    .ifPresent(h -> cir.setReturnValue(h.value().createWorldDimensions()));
        }
    }
}
