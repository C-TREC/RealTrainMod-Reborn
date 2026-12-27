package tw.com.c_trec.rtmr.util;

/** the height of a model's faces, for grids of what lies under or over a place */
public final class FaceHeight {
    private FaceHeight() {
    }

    /** twice the ground the face covers, with a sign for the way it turns */
    private static float covers(float ax, float az, float bx, float bz, float cx, float cz) {
        return (bz - cz) * (ax - cx) + (cx - bx) * (az - cz);
    }

    /** the face covers no ground */
    public static boolean isUpright(float ax, float az, float bx, float bz, float cx, float cz) {
        return Math.abs(covers(ax, az, bx, bz, cx, cz)) < 1.0E-9F;
    }

    /** of the face with the corners a, b and c at x, z, or NaN beside it and for an upright one */
    public static float at(float ax, float ay, float az, float bx, float by, float bz, float cx, float cy, float cz, float x, float z) {
        if (isUpright(ax, az, bx, bz, cx, cz)) return Float.NaN;
        float d = covers(ax, az, bx, bz, cx, cz);
        float u = ((bz - cz) * (x - cx) + (cx - bx) * (z - cz)) / d;
        float w = ((cz - az) * (x - cx) + (ax - cx) * (z - cz)) / d;
        if (u < -1.0E-5F || w < -1.0E-5F || u + w > 1.00001F) return Float.NaN;
        return u * ay + w * by + (1.0F - u - w) * cy;
    }
}
