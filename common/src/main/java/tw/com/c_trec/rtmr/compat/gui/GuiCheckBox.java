package tw.com.c_trec.rtmr.compat.gui;

import tw.com.c_trec.rtmr.ngtlib.renderer.compat.LegacyGL;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;

/**
 * Forge {@code cpw.mods.fml.client.config.GuiCheckBox} (1.7.10; 1.12 net.minecraftforge.fml.client.config.GuiCheckBox
 * is the same): an 11 px box drawn from the button texture (GuiUtils#drawContinuousTexturedBox, borders 2/3/2/2), "x"
 * when checked, the label to the right; a click toggles the state and reports the press.
 */
@Environment(EnvType.CLIENT)
public class GuiCheckBox extends GuiButton {
    private boolean isChecked;
    private final int boxWidth;

    public GuiCheckBox(int id, int xPos, int yPos, String displayString, boolean isChecked) {
        super(id, xPos, yPos, displayString);
        this.isChecked = isChecked;
        this.boxWidth = 11;
        this.height = 11;
        this.width = this.boxWidth + 2 + FontRenderer.get().getStringWidth(displayString);
    }

    @Override
    public void drawButton(Minecraft mc, int mouseX, int mouseY, float partialTicks) {
        if (this.visible) {
            this.hovered = mouseX >= this.x && mouseY >= this.y && mouseX < this.x + this.boxWidth && mouseY < this.y + this.height;
            drawContinuousTexturedBox(this, this.x, this.y, 0, 46, this.boxWidth, this.height, 200, 20, 2, 3, 2, 2);
            this.mouseDragged(mc, mouseX, mouseY);
            int color = 14737632;

            if (this.packedFGColour != 0) {
                color = this.packedFGColour;
            } else if (!this.enabled) {
                color = 10526880;
            }

            if (this.isChecked) {
                this.drawCenteredString(FontRenderer.get(), "x", this.x + this.boxWidth / 2 + 1, this.y + 1, 14737632);
            }

            this.drawString(FontRenderer.get(), this.displayString, this.x + this.boxWidth + 2, this.y + 2, color);
        }
    }

    @Override
    public boolean mousePressed(Minecraft mc, int mouseX, int mouseY) {
        if (this.enabled && this.visible && mouseX >= this.x && mouseY >= this.y && mouseX < this.x + this.width && mouseY < this.y + this.height) {
            this.isChecked = !this.isChecked;
            return true;
        }
        return false;
    }

    public boolean isChecked() {
        return this.isChecked;
    }

    public void setIsChecked(boolean isChecked) {
        this.isChecked = isChecked;
    }

    /** Forge GuiUtils#drawContinuousTexturedBox with the button texture (borders kept, the inside tiled) */
    static void drawContinuousTexturedBox(Gui gui, int x, int y, int u, int v, int width, int height, int textureWidth, int textureHeight,
                                          int topBorder, int bottomBorder, int leftBorder, int rightBorder) {
        LegacyGui.bindTexture(BUTTON_TEXTURES);
        LegacyGL.color(1.0F, 1.0F, 1.0F, 1.0F);
        tw.com.c_trec.rtmr.ngtlib.renderer.compat.GL11.glEnable(tw.com.c_trec.rtmr.ngtlib.renderer.compat.GL11.GL_BLEND);
        tw.com.c_trec.rtmr.ngtlib.renderer.compat.GL11.glBlendFunc(tw.com.c_trec.rtmr.ngtlib.renderer.compat.GL11.GL_SRC_ALPHA, tw.com.c_trec.rtmr.ngtlib.renderer.compat.GL11.GL_ONE_MINUS_SRC_ALPHA);

        int fillerWidth = textureWidth - leftBorder - rightBorder;
        int fillerHeight = textureHeight - topBorder - bottomBorder;
        int canvasWidth = width - leftBorder - rightBorder;
        int canvasHeight = height - topBorder - bottomBorder;
        int xPasses = canvasWidth / fillerWidth;
        int remainderWidth = canvasWidth % fillerWidth;
        int yPasses = canvasHeight / fillerHeight;
        int remainderHeight = canvasHeight % fillerHeight;

        // corners
        gui.drawTexturedModalRect(x, y, u, v, leftBorder, topBorder);
        gui.drawTexturedModalRect(x + leftBorder + canvasWidth, y, u + leftBorder + fillerWidth, v, rightBorder, topBorder);
        gui.drawTexturedModalRect(x, y + topBorder + canvasHeight, u, v + topBorder + fillerHeight, leftBorder, bottomBorder);
        gui.drawTexturedModalRect(x + leftBorder + canvasWidth, y + topBorder + canvasHeight, u + leftBorder + fillerWidth, v + topBorder + fillerHeight, rightBorder, bottomBorder);

        for (int i = 0; i < xPasses + (remainderWidth > 0 ? 1 : 0); i++) {
            int w = i == xPasses ? remainderWidth : fillerWidth;
            // top and bottom border
            gui.drawTexturedModalRect(x + leftBorder + (i * fillerWidth), y, u + leftBorder, v, w, topBorder);
            gui.drawTexturedModalRect(x + leftBorder + (i * fillerWidth), y + topBorder + canvasHeight, u + leftBorder, v + topBorder + fillerHeight, w, bottomBorder);

            // throw in some filler for good measure
            for (int j = 0; j < yPasses + (remainderHeight > 0 ? 1 : 0); j++) {
                gui.drawTexturedModalRect(x + leftBorder + (i * fillerWidth), y + topBorder + (j * fillerHeight), u + leftBorder, v + topBorder, w, j == yPasses ? remainderHeight : fillerHeight);
            }
        }

        // side borders
        for (int j = 0; j < yPasses + (remainderHeight > 0 ? 1 : 0); j++) {
            int h = j == yPasses ? remainderHeight : fillerHeight;
            gui.drawTexturedModalRect(x, y + topBorder + (j * fillerHeight), u, v + topBorder, leftBorder, h);
            gui.drawTexturedModalRect(x + leftBorder + canvasWidth, y + topBorder + (j * fillerHeight), u + leftBorder + fillerWidth, v + topBorder, rightBorder, h);
        }
    }
}
