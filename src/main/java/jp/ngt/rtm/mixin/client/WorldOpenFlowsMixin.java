package jp.ngt.rtm.mixin.client;

import com.mojang.serialization.Dynamic;
import jp.ngt.rtm.compat.world.convert.LegacyWorld;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.BackupConfirmScreen;
import net.minecraft.client.gui.screens.worldselection.EditWorldScreen;
import net.minecraft.client.gui.screens.worldselection.WorldOpenFlows;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.level.storage.LevelStorageSource;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Vanilla only offers a backup for snapshot upgrades / downgrades, not for a 1.7.10 / 1.12.2 world opened in a 1.20.4
 * release. Before the RTM conversion of an old Forge world starts, ask with vanilla's backup screen.
 * {@code loadLevel(..., askForBackup = true, ...)} is the call made when a world is opened (checkForBackupAndLoad).
 */
@Mixin(WorldOpenFlows.class)
public abstract class WorldOpenFlowsMixin {
    @Shadow
    @Final
    private Minecraft minecraft;
    @Unique
    private boolean rtm$conversionConfirmed;

    @Shadow
    private void loadLevel(LevelStorageSource.LevelStorageAccess access, Dynamic<?> data, boolean safeMode,
                           boolean askForBackup, Runnable onCancel) {
        throw new AssertionError();
    }

    @Inject(method = "loadLevel", at = @At("HEAD"), cancellable = true)
    private void rtm$askBackupBeforeConversion(LevelStorageSource.LevelStorageAccess access, Dynamic<?> data, boolean safeMode,
                                               boolean askForBackup, Runnable onCancel, CallbackInfo ci) {
        if (jp.ngt.rtm.compat.world.convert.ModelPackWaitScreen.mustWait()) {
            // model packs still constructing (1.12 finished before the main menu): open the world afterwards
            ci.cancel();
            this.minecraft.setScreen(new jp.ngt.rtm.compat.world.convert.ModelPackWaitScreen(
                    () -> this.loadLevel(access, data, safeMode, askForBackup, onCancel)));
            return;
        }
        if (!askForBackup || this.rtm$conversionConfirmed) {
            this.rtm$conversionConfirmed = false;
            return;
        }
        LegacyWorld w = LegacyWorld.forRoot(access.getLevelPath(LevelResource.ROOT));
        if (!w.isLegacy() || w.conversionStarted()) return;
        ci.cancel();
        Component title = Component.translatableWithFallback("rtm.legacyWorld.backupQuestion",
                "Convert this old RealTrainMod world?").withColor(0xFFDF2020);
        Component text = Component.translatableWithFallback("rtm.legacyWorld.backupWarning",
                "This world was saved by %s. RTM rails, signals, installed objects and trains are converted to 1.20.4 "
                        + "when their chunks load; blocks, tile entities and entities of other mods are removed. "
                        + "This cannot be undone: make a backup first.", w.describe());
        this.minecraft.setScreen(new BackupConfirmScreen(() -> {
            access.safeClose();
            onCancel.run();
        }, (backup, eraseCache) -> {
            if (backup) {
                EditWorldScreen.makeBackupAndShowToast(access);
            }
            this.rtm$conversionConfirmed = true;
            this.loadLevel(access, data, safeMode, askForBackup, onCancel);
        }, title, text, false));
    }
}
