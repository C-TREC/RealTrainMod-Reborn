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

package jp.ngt.ngtlib.renderer.model;

import tw.com.c_trec.rtmr.ngtlib.renderer.model.PackedGeometry;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;

@Environment(EnvType.CLIENT)
public abstract class TextureCoordinate {
    public static TextureCoordinate create(float u, float v, VecAccuracy par3) {
        switch (par3) {
            case LOW:
                return new TexCoordinateShort(u, v);
            case MEDIUM:
                return new TexCoordinateFloat(u, v);
            default:
                return new TexCoordinateFloat(u, v);
        }
    }

    public abstract float getU();

    public abstract float getV();

    public abstract TextureCoordinate copy();

    // raw access for PackedGeometry (see Vertex)

    /** 0 = TexCoordinateFloat, 1 = TexCoordinateShort, -1 = another subclass (not packed) */
    public int packKind() {
        return -1;
    }

    public int packRaw(int i) {
        throw new UnsupportedOperationException();
    }

    /** {@link #packKind} of the texture coordinates {@link #create} makes with this accuracy */
    public static int packKindOf(VecAccuracy accuracy) {
        return accuracy == VecAccuracy.LOW ? 1 : 0;
    }

    /** {@link #packRaw} of the texture coordinate {@link #create} makes of this value, without creating it */
    public static int createdRaw(float value, VecAccuracy accuracy) {
        return accuracy == VecAccuracy.LOW ? TexCoordinateShort.encode(value) : Float.floatToRawIntBits(value);
    }

    public static TextureCoordinate unpack(int kind, int u, int v) {
        return kind == 0 ? new TexCoordinateFloat(Float.intBitsToFloat(u), Float.intBitsToFloat(v))
                : new TexCoordinateShort((short) u, (short) v);
    }

    public static float unpackedValue(int kind, int raw) {
        return kind == 0 ? Float.intBitsToFloat(raw) : TexCoordinateShort.decodeShort((short) raw);
    }

    private static final class TexCoordinateFloat extends TextureCoordinate {
        @Override
        public int packKind() {
            return 0;
        }

        @Override
        public int packRaw(int i) {
            return Float.floatToRawIntBits(i == 0 ? this.u : this.v);
        }

        private final float u, v;

        public TexCoordinateFloat(float u, float v) {
            this.u = u;
            this.v = v;
        }

        @Override
        public float getU() {
            return this.u;
        }

        @Override
        public float getV() {
            return this.v;
        }

        @Override
        public TextureCoordinate copy() {
            return new TexCoordinateFloat(this.getU(), this.getV());
        }
    }

    private static final class TexCoordinateShort extends TextureCoordinate {
        private final short u, v;

        public TexCoordinateShort(float u, float v) {
            this.u = encode(u);
            this.v = encode(v);
        }

        /** the stored shorts as they are (PackedGeometry) */
        TexCoordinateShort(short u, short v) {
            this.u = u;
            this.v = v;
        }

        @Override
        public int packKind() {
            return 1;
        }

        @Override
        public int packRaw(int i) {
            return i == 0 ? this.u : this.v;
        }

        static float decodeShort(short par1) {
            return (float) par1 * 0.0005F;
        }

        @Override
        public float getU() {
            return this.decode(this.u);
        }

        @Override
        public float getV() {
            return this.decode(this.v);
        }

        static short encode(float par1) {
            return (short) (par1 * 2000.0F);
        }

        private float decode(short par1) {
            return decodeShort(par1);
        }

        @Override
        public TextureCoordinate copy() {
            return new TexCoordinateShort(this.getU(), this.getV());
        }
    }
}