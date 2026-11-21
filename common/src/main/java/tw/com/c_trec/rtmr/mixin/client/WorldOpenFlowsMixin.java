package tw.com.c_trec.rtmr.mixin.client;

import tw.com.c_trec.rtmr.compat.world.convert.LegacyWorld;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.BackupConfirmScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.worldselection.EditWorldScreen;
import net.minecraft.client.gui.screens.worldselection.WorldOpenFlows;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.storage.LevelStorageSource;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Vanilla only offers a backup for snapshot upgrades / downgrades, not for a 1.7.10 / 1.12.2 world opened in a 1.20.1
 * release. Before the RTM conversion of an old Forge world starts, ask with vanilla's backup screen.
 * port (1.20.1): {@code doLoadLevel(lastScreen, name, safeMode, checkAskForBackup = true)} is the call made when a
 * world is opened ({@code loadLevel}); 1.20.4 had {@code loadLevel(access, data, safeMode, askForBackup, onCancel)}.
 * Cancelling returns to {@code lastScreen} (BackupConfirmScreen's own cancel), as the 1.20.4 onCancel did.
 */
@Mixin(WorldOpenFlows.class)
public abstract class WorldOpenFlowsMixin {
    @Shadow
    @Final
    private Minecraft minecraft;
    @Shadow
    @Final
    private LevelStorageSource levelSource;
    @Unique
    private boolean rtm$conversionConfirmed;

    @Shadow
    private void doLoadLevel(Screen lastScreen, String levelName, boolean safeMode, boolean checkAskForBackup) {
        throw new AssertionError();
    }

    @Inject(method = "doLoadLevel", at = @At("HEAD"), cancellable = true)
    private void rtm$askBackupBeforeConversion(Screen lastScreen, String levelName, boolean safeMode, boolean checkAskForBackup,
                                               CallbackInfo ci) {
        if (tw.com.c_trec.rtmr.compat.world.convert.ModelPackWaitScreen.mustWait()) {
            // model packs still constructing (1.12 finished before the main menu): open the world afterwards
            ci.cancel();
            this.minecraft.setScreen(new tw.com.c_trec.rtmr.compat.world.convert.ModelPackWaitScreen(
                    () -> this.doLoadLevel(lastScreen, levelName, safeMode, checkAskForBackup)));
            return;
        }
        if (!checkAskForBackup || this.rtm$conversionConfirmed) {
            this.rtm$conversionConfirmed = false;
            return;
        }
        LegacyWorld w = LegacyWorld.forRoot(this.levelSource.getBaseDir().resolve(levelName));
        if (!w.isLegacy() || w.conversionStarted()) return;
        ci.cancel();
        Component title = Component.translatableWithFallback("rtm.legacyWorld.backupQuestion",
                "Convert this old RealTrainMod world?").withStyle(s -> s.withColor(0xDF2020));
        Component text = Component.translatableWithFallback("rtm.legacyWorld.backupWarning",
                "This world was saved by %s. RTM rails, signals, installed objects and trains are converted to 1.20.1 "
                        + "when their chunks load; blocks, tile entities and entities of other mods are removed. "
                        + "This cannot be undone: make a backup first.", w.describe());
        this.minecraft.setScreen(new BackupConfirmScreen(lastScreen, (backup, eraseCache) -> {
            if (backup) {
                EditWorldScreen.makeBackupAndShowToast(this.levelSource, levelName);
            }
            this.rtm$conversionConfirmed = true;
            this.doLoadLevel(lastScreen, levelName, safeMode, checkAskForBackup);
        }, title, text, false));
    }
}
