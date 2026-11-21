package tw.com.c_trec.rtmr.mcte.mixin.client;

import jp.ngt.mcte.world.WorldTypePictorial;
import net.minecraft.client.gui.screens.worldselection.PresetEditor;
import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState;
import net.minecraft.core.Holder;
import net.minecraft.world.level.levelgen.presets.WorldPreset;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * "Customize" for the pictorial preset (1.12 WorldTypePictorial#isCustomizable / onCustomizeButton ->
 * GuiCreatePictorialWorld). 1.20's PresetEditor.EDITORS is an immutable map, so the lookup is extended here.
 */
@Mixin(WorldCreationUiState.class)
public abstract class WorldCreationUiStateMixin {
    @Inject(method = "getPresetEditor", at = @At("RETURN"), cancellable = true)
    private void mcte$pictorialEditor(CallbackInfoReturnable<PresetEditor> cir) {
        if (cir.getReturnValue() != null) return;
        Holder<WorldPreset> holder = ((WorldCreationUiState) (Object) this).getWorldType().preset();
        if (holder != null && holder.is(WorldTypePictorial.PRESET)) {
            cir.setReturnValue(jp.ngt.mcte.gui.GuiCreatePictorialWorld.EDITOR);
        }
    }
}
