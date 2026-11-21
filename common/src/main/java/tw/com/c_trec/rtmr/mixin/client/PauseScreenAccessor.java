package tw.com.c_trec.rtmr.mixin.client;

import net.minecraft.client.gui.screens.PauseScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** port (1.20.1): PauseScreen#showsPauseMenu came with 1.20.2 */
@Mixin(PauseScreen.class)
public interface PauseScreenAccessor {
    @Accessor("showPauseMenu")
    boolean rtm$showPauseMenu();
}
