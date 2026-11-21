package tw.com.c_trec.rtmr.compat.gui;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;

/**
 * The 1.12 GuiScreen methods shared by {@link GuiScreen} and {@link GuiContainer} (1.12 GuiContainer extended
 * GuiScreen; here they extend different vanilla screens). Code that took a 1.12 GuiScreen parameter takes a vanilla
 * {@code Screen} and uses this interface.
 */
@Environment(EnvType.CLIENT)
public interface LegacyScreen {
    void drawScreen(int mouseX, int mouseY, float partialTicks);

    void setWorldAndResolution(Minecraft mc, int width, int height);

    void drawHoveringText(java.util.List<String> textLines, int x, int y);

    /** the 1.12 buttonList (debugging / dev GUI test) */
    java.util.List<GuiButton> legacyButtons();
}
