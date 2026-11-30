/*
 *
 *  * AppleExtended
 *  *
 *  * Original code (c) 2020 anatawa12 and other contributors.
 *  * Modifications (c) 2026 Applepie.
 *  * Modifications (c) 2026 C-TREC (RealTrainMod:Reborn): ported to Minecraft 1.20.1 (Fabric / Forge).
 *  *
 *  * This file is part of AppleExtended, which is a derivative work of fixRTM.
 *  * Both are licensed under the GNU Lesser General Public License version 3.
 *  * See LICENSE.txt in the mod root for full license text.
 *
 *
 */

package jp.ngt.ngtlib.renderer.media;

import tw.com.c_trec.rtmr.ngtlib.renderer.media.LegacyTextureUtil;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;


import java.awt.*;
import java.awt.image.BufferedImage;

@Environment(EnvType.CLIENT)
public class ScreenCapture extends ImageBase {
    private final Robot robot;
    private final Dimension screenSize;
    private int texId = -1;

    private ScreenCapture() throws AWTException {
        this.robot = new Robot();
        this.screenSize = Toolkit.getDefaultToolkit().getScreenSize();
        this.texId = LegacyTextureUtil.glGenTextures();
    }

    public static ScreenCapture create() {
        try {
            ScreenCapture capture = new ScreenCapture();
            return capture;
        } catch (AWTException e) {
            // port: also on macOS, where the 1.20 client stays headless (RTMCore.onInitialize): new Robot() throws
            // AWTException("headless environment") there, so the desktop monitor shows nothing (1.12 had a display)
            return null;
        }
    }

	/*public BufferedImage getImage(int startX, int startY, int endX, int endY)
	{
		BufferedImage image = this.robot.createScreenCapture(new Rectangle(startX, startY, endX, endY));
		TextureUtil.uploadTextureImage(this.texId, image);
        return image;
	}*/

    public int getWidth() {
        return this.screenSize.width;
    }

    public int getHeight() {
        return this.screenSize.height;
    }

    @Override
    public BufferedImage getImage() {
        BufferedImage image = this.robot.createScreenCapture(new Rectangle(0, 0, this.screenSize.width, this.screenSize.height));
        this.uploadTexture(this.texId, image);
        return image;
    }

    @Override
    public int getTextureId() {
        return this.texId;
    }
}