package tw.com.c_trec.rtmr.compat.gui;

import com.mojang.blaze3d.platform.Window;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;

/** 1.12 {@code net.minecraft.client.gui.ScaledResolution} from the 1.20 window GUI scale */
@Environment(EnvType.CLIENT)
public class ScaledResolution {
    private final double scaledWidthD;
    private final double scaledHeightD;
    private final int scaledWidth;
    private final int scaledHeight;
    private final int scaleFactor;

    public ScaledResolution(Minecraft mc) {
        Window w = mc.getWindow();
        this.scaleFactor = (int) w.getGuiScale();
        this.scaledWidthD = (double) w.getWidth() / (double) this.scaleFactor;
        this.scaledHeightD = (double) w.getHeight() / (double) this.scaleFactor;
        this.scaledWidth = w.getGuiScaledWidth();
        this.scaledHeight = w.getGuiScaledHeight();
    }

    public int getScaledWidth() {
        return this.scaledWidth;
    }

    public int getScaledHeight() {
        return this.scaledHeight;
    }

    public double getScaledWidth_double() {
        return this.scaledWidthD;
    }

    public double getScaledHeight_double() {
        return this.scaledHeightD;
    }

    public int getScaleFactor() {
        return this.scaleFactor;
    }
}
