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
import tw.com.c_trec.rtmr.ngtlib.renderer.media.MediaLimits;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;


import java.awt.image.BufferedImage;
import java.io.IOException;
import java.net.MalformedURLException;
import java.net.URL;
import tw.com.c_trec.rtmr.util.RepeatLog;

@Environment(EnvType.CLIENT)
public class Picture extends ImageBase {
    protected final String url;
    protected BufferedImage image;
    protected int textureId = -1;
    /** the response was rejected (MediaLimits); not loaded again */
    protected boolean rejected;

    protected Picture(String par1) {
        this.url = par1;
    }

    public static Picture create(String par1) {
        if (par1.isEmpty()) {
            return null;
        }

        if (par1.endsWith(".gif")) {
            return new AnimatedPicture(par1);
        }
        return new Picture(par1);
    }

    /**
     * Kept as in 1.12 (see PORTING.md, media): any URL scheme java.net.URL opens (http(s), ftp, file, jar), read
     * synchronously on the render thread without timeouts; on an IOException (404, no connection) the texture id stays
     * -1 and the next frame tries again.
     * the response is read up to {@link MediaLimits#maxBytes} and decoded only when it
     * is an image within {@link MediaLimits#maxImageSize}; a larger response, a non-image or a decode error is logged
     * and the picture stays empty, not loaded again until /ngt clearMedia (1.12 threw an NPE out of uploadTexture on a
     * non-image, crashing the client, and did not load it again either). Every BufferedImage type is uploaded (ImageBase).
     */
    protected void loadImage() {
        byte[] data;
        try {
            data = MediaLimits.readLimited(new URL(this.url));
        } catch (MalformedURLException e) {
            RepeatLog.error("picture " + this.url + " " + e, "[media] not a URL: " + this.url, e);
            return;
        } catch (IOException e) {
            RepeatLog.error("picture " + this.url + " " + e, "[media] cannot load " + this.url, e);
            return;
        } catch (MediaLimits.RejectedException e) {
            this.reject(e);
            return;
        }

        try {
            this.image = MediaLimits.decode(data);
        } catch (MediaLimits.RejectedException e) {
            this.reject(e);
            return;
        }

        this.textureId = LegacyTextureUtil.glGenTextures();
        this.uploadTexture(this.textureId, this.image);
    }

    private void reject(MediaLimits.RejectedException e) {
        this.rejected = true;
        this.image = null;
        MediaLimits.logRejected(this.url, e);
    }

    @Override
    public BufferedImage getImage() {
        if (this.textureId < 0 && !this.rejected) {
            this.loadImage();
            // not loaded, tried again next frame: the monitor is drawn every frame, not replayed
            if (this.textureId < 0 && !this.rejected) {
                tw.com.c_trec.rtmr.ngtlib.renderer.compat.LegacyDrawRecorder.mediaChanging();
            }
        }
        return this.image;
    }

    @Override
    public int getTextureId() {
        return this.textureId;
    }
}