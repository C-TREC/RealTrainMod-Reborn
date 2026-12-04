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

package jp.ngt.ngtlib.renderer;

import tw.com.c_trec.rtmr.ngtlib.renderer.compat.LegacyGL;
import tw.com.c_trec.rtmr.ngtlib.renderer.compat.GL11;

import java.nio.*;
import java.util.Arrays;

/**
 * 旧Tessellatorを非static化して再利用可能にしたもの
 *
 */
public final class VertexArray extends GLObject implements IRenderer {
    private static final int NATIVE_BUFFER_SIZE = 0x600000;//0x200000=2097152//速度に影響なし?

    private int[] rawBuffer;
    /**
     * The index into the raw buffer to be used for the next data.
     */
    private int rawBufferIndex;
    private int rawBufferSize = 0;
    /**
     * The number of vertices to be drawn in the next draw call. Reset to 0 between draw calls.
     */
    private int vertexCount;

    private float textureU, textureV;
    private int color;
    private int normal;
    private int brightness;

    private int drawMode;

    private boolean hasTexture;
    private boolean hasColor;
    private boolean hasNormals;
    private boolean hasBrightness;

    private boolean isColorDisabled;

    private boolean isDrawing;

    public VertexArray(int id, int size) {
        super(id);
    }

    /** the vertex data last copied by render(true) (was the native buffer); render(false) redraws it */
    private int[] compiled;
    private int compiledCount;
    private boolean cTexture, cColor, cNormals, cBrightness;

    public void render(boolean compile) {
        if (compile) {
            this.compiled = this.vertexCount > 0 ? Arrays.copyOf(this.rawBuffer, this.vertexCount << 3) : null;
            this.compiledCount = this.vertexCount;
            this.cTexture = this.hasTexture;
            this.cColor = this.hasColor;
            this.cNormals = this.hasNormals;
            this.cBrightness = this.hasBrightness;
        }
        if (this.compiled != null) {
            // client-array glDrawArrays -> legacy GL mesh (recorded with its own copy when a display list is compiling)
            // port (perf): drawn now (no Iris shadow-map split outside the shadow pass, see LegacyGL.Mesh)
            LegacyGL.meshFromRaw(this.drawMode, this.compiled, this.compiledCount,
                    this.cTexture, this.cColor, this.cNormals, this.cBrightness, true).end();
        }
    }

    @Override
    public int draw() {
        if (!this.isDrawing) {
            throw new IllegalStateException("Not tesselating!");
        } else {
            this.isDrawing = false;

            this.render(true);

            if (this.rawBufferSize > 0x20000 && this.rawBufferIndex < (this.rawBufferSize << 3)) {
                this.rawBufferSize = 0x10000;
                this.rawBuffer = new int[this.rawBufferSize];
            }

            int i = this.rawBufferIndex << 2;
            //this.reset();
            return i;
        }
    }

    private void reset() {
        this.vertexCount = 0;
        this.rawBufferIndex = 0;
    }

    @Override
    public void startDrawing(int par1) {
        if (this.isDrawing) {
            throw new IllegalStateException("Already tesselating!");
        } else {
            this.isDrawing = true;
            this.reset();
            this.drawMode = par1;
            this.hasNormals = false;
            this.hasColor = false;
            this.hasTexture = false;
            this.hasBrightness = false;
            this.isColorDisabled = false;
        }
    }

    public void setTextureUV(float par1, float par3) {
        this.hasTexture = true;
        this.textureU = par1;
        this.textureV = par3;
    }

    @Override
    public void setBrightness(int par1) {
        this.hasBrightness = true;
        this.brightness = par1;
    }

    @Override
    public void setColor(int r, int g, int b, int a) {
        if (!this.isColorDisabled) {
            r = r > 255 ? 255 : (r < 0 ? 0 : r);
            g = g > 255 ? 255 : (g < 0 ? 0 : g);
            b = b > 255 ? 255 : (b < 0 ? 0 : b);
            a = a > 255 ? 255 : (a < 0 ? 0 : a);

            this.hasColor = true;

            if (ByteOrder.nativeOrder() == ByteOrder.LITTLE_ENDIAN) {
                this.color = a << 24 | b << 16 | g << 8 | r;
            } else {
                this.color = r << 24 | g << 16 | b << 8 | a;
            }
        }
    }

    @Override
    public void addVertexWithUV(float par1, float par3, float par5, float par7, float par9) {
        this.setTextureUV(par7, par9);
        this.addVertex(par1, par3, par5);
    }

    /**
     * Adds a vertex with the specified x,y,z to the current draw call. It will trigger a draw() if the buffer gets full.
     */
    public void addVertex(float par1, float par3, float par5) {
        if (this.rawBufferIndex >= this.rawBufferSize - 32) {
            if (this.rawBufferSize == 0) {
                this.rawBufferSize = 0x10000;
                this.rawBuffer = new int[this.rawBufferSize];
            } else {
                this.rawBufferSize *= 2;
                this.rawBuffer = Arrays.copyOf(this.rawBuffer, this.rawBufferSize);
            }
        }

        this.rawBuffer[this.rawBufferIndex + 0] = Float.floatToRawIntBits(par1);
        this.rawBuffer[this.rawBufferIndex + 1] = Float.floatToRawIntBits(par3);
        this.rawBuffer[this.rawBufferIndex + 2] = Float.floatToRawIntBits(par5);

        if (this.hasTexture) {
            this.rawBuffer[this.rawBufferIndex + 3] = Float.floatToRawIntBits(this.textureU);
            this.rawBuffer[this.rawBufferIndex + 4] = Float.floatToRawIntBits(this.textureV);
        }

        if (this.hasColor) {
            this.rawBuffer[this.rawBufferIndex + 5] = this.color;
        }

        if (this.hasNormals) {
            this.rawBuffer[this.rawBufferIndex + 6] = this.normal;
        }

        if (this.hasBrightness) {
            this.rawBuffer[this.rawBufferIndex + 7] = this.brightness;
        }

        this.rawBufferIndex += 8;
        ++this.vertexCount;
    }

    public void setColorOpaque_I(int par1) {
        this.setColorRGBA_I(par1, 0xFF);
    }

    public void setColorRGBA_I(int par1, int par2) {
        int k = par1 >> 16 & 0xFF;
        int l = par1 >> 8 & 0xFF;
        int i1 = par1 & 0xFF;
        this.setColor(k, l, i1, par2);
    }

    public void disableColor() {
        this.isColorDisabled = true;
    }

    /**
     * Sets the normal for the current draw call.
     */
    @Override
    public void setNormal(float par1, float par2, float par3) {
        this.hasNormals = true;
        int b0 = (int) (par1 * 127.0F);
        int b1 = (int) (par2 * 127.0F);
        int b2 = (int) (par3 * 127.0F);
        this.normal = b0 & 0xFF | (b1 & 0xFF) << 8 | (b2 & 0xFF) << 16;
    }
}
