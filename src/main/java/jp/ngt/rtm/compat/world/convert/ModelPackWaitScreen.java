package jp.ngt.rtm.compat.world.convert;

import jp.ngt.rtm.modelpack.ModelPackManager;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/**
 * Shown when a world is opened while the client is still constructing the RTM model packs (1.12 finished that during
 * game start-up, before the main menu; tile entity / entity renderers assume constructed model sets). Opens the world
 * once construction is done.
 */
@Environment(EnvType.CLIENT)
public final class ModelPackWaitScreen extends Screen {
    private final Runnable then;
    private boolean done;

    public ModelPackWaitScreen(Runnable then) {
        super(Component.translatableWithFallback("rtm.modelPackWait", "Constructing RTM model packs..."));
        this.then = then;
    }

    public static boolean mustWait() {
        // not while the client waits for the model packs of a server (useServerModelPack): that needs a world first
        return !ModelPackManager.INSTANCE.modelConstructed && !jp.ngt.rtm.modelpack.init.ModelPackLoadThread.isWaitingForServer();
    }

    @Override
    public void tick() {
        if (!this.done && !mustWait()) {
            this.done = true;
            this.minecraft.tell(this.then); // not inside the screen tick: opening the world replaces this screen
        }
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        this.renderBackground(g, mouseX, mouseY, partialTick);
        g.drawCenteredString(this.font, this.title, this.width / 2, this.height / 2 - 4, 0xFFFFFF);
    }

    @Override
    public boolean shouldCloseOnEsc() {
        return false;
    }
}
