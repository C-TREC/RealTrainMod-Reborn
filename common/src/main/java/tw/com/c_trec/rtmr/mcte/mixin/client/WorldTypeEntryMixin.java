package tw.com.c_trec.rtmr.mcte.mixin.client;

import jp.ngt.mcte.MCTE;
import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.levelgen.presets.WorldPreset;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Optional;

/**
 * The "World Type" button text of the MCTE presets: 1.12 showed {@code I18n.format("generator." + worldType.getName())}
 * ("generator.pictorial" = Pictorial / ピクトリアル from the 1.12 lang files; "generator.script" had no translation,
 * so the key itself was shown). 1.20 would look up "generator.mcte.pictorial".
 */
@Mixin(WorldCreationUiState.WorldTypeEntry.class)
public abstract class WorldTypeEntryMixin {
    @Shadow
    @Final
    private Holder<WorldPreset> preset;

    @Inject(method = "describePreset", at = @At("HEAD"), cancellable = true)
    private void mcte$legacyName(CallbackInfoReturnable<Component> cir) {
        if (this.preset == null) return;
        Optional<ResourceKey<WorldPreset>> key = this.preset.unwrapKey();
        if (key.isPresent() && MCTE.MODID.equals(key.get().location().getNamespace())) {
            cir.setReturnValue(Component.translatable("generator." + key.get().location().getPath()));
        }
    }
}
