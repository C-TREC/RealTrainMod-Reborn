package tw.com.c_trec.rtmr.compat.dh;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;

/**
 * A model as plain triangles for the far view: three corners per triangle (x, y, z in blocks, relative to the model's
 * block) and one colour per triangle (RGB of its texture, colour and vertex colours, averaged). Immutable once made.
 */
public final class FarMesh {
    public static final FarMesh EMPTY = new FarMesh(new float[0], new int[0]);

    /** 9 floats per triangle */
    public final float[] xyz;
    /** 0xRRGGBB per triangle */
    public final int[] rgb;

    public FarMesh(float[] xyz, int[] rgb) {
        this.xyz = xyz;
        this.rgb = rgb;
    }

    public int triangles() {
        return this.rgb.length;
    }

    public boolean isEmpty() {
        return this.rgb.length == 0;
    }

    void write(DataOutputStream out) throws IOException {
        out.writeInt(this.rgb.length);
        for (float f : this.xyz) out.writeFloat(f);
        for (int c : this.rgb) out.writeInt(c);
    }

    static FarMesh read(DataInputStream in) throws IOException {
        int n = in.readInt();
        if (n < 0 || n > 4_000_000) throw new IOException("bad far mesh size " + n);
        float[] xyz = new float[n * 9];
        for (int i = 0; i < xyz.length; ++i) xyz[i] = in.readFloat();
        int[] rgb = new int[n];
        for (int i = 0; i < n; ++i) rgb[i] = in.readInt();
        return new FarMesh(xyz, rgb);
    }
}
