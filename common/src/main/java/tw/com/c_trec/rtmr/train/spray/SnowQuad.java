package tw.com.c_trec.rtmr.train.spray;

import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.world.phys.Vec3;

/** the corners of a puff that is cut off along the walls of a car. One is used again for all of a frame */
final class SnowQuad {
    /** each cut adds one corner at most */
    private static final int MOST = 8;

    /** where a picture is on its texture */
    record Picture(float u0, float v0, float u1, float v1) {
    }

    private record Corner(double x, double y, double z, float u, float v, float shade) {
        Corner towards(Corner o, double part) {
            float p = (float) part;
            return new Corner(this.x + (o.x - this.x) * part, this.y + (o.y - this.y) * part, this.z + (o.z - this.z) * part,
                    this.u + (o.u - this.u) * p, this.v + (o.v - this.v) * p, this.shade + (o.shade - this.shade) * p);
        }
    }

    private Corner[] corners = new Corner[MOST], uncut = new Corner[MOST];
    private int count;

    void begin() {
        this.count = 0;
    }

    void corner(double x, double y, double z, float u, float v, float shade) {
        this.corners[this.count++] = new Corner(x, y, z, u, v, shade);
    }

    /** leaves what is on the side of the plane through {@code on} that {@code normal} points to */
    void cut(Vec3 on, Vec3 normal) {
        Corner[] before = this.corners;
        int n = this.count;
        this.corners = this.uncut;
        this.uncut = before;
        this.count = 0;
        for (int i = 0; i < n; ++i) {
            Corner a = before[i], b = before[(i + 1) % n];
            double da = distance(a, on, normal), db = distance(b, on, normal);
            if (da >= 0.0D) this.add(a);
            if (da >= 0.0D != db >= 0.0D) this.add(a.towards(b, da / (da - db)));
        }
    }

    private void add(Corner corner) {
        if (this.count < MOST) this.corners[this.count++] = corner;
    }

    private static double distance(Corner corner, Vec3 on, Vec3 normal) {
        return (corner.x - on.x) * normal.x + (corner.y - on.y) * normal.y + (corner.z - on.z) * normal.z;
    }

    void draw(VertexConsumer buffer, float alpha, int light) {
        for (int i = 1; i + 1 < this.count; i += 2) {
            this.vertex(buffer, 0, alpha, light);
            this.vertex(buffer, i, alpha, light);
            this.vertex(buffer, i + 1, alpha, light);
            this.vertex(buffer, Math.min(i + 2, this.count - 1), alpha, light);
        }
    }

    private void vertex(VertexConsumer buffer, int i, float alpha, int light) {
        Corner c = this.corners[i];
        vertex(buffer, c.x, c.y, c.z, c.u, c.v, c.shade, alpha, light);
    }

    static void vertex(VertexConsumer buffer, double x, double y, double z, float u, float v, float shade, float alpha, int light) {
        // what is in the shade is a little blue
        buffer.vertex(x, y, z).uv(u, v).color(shade, shade, Math.min(1.0F, shade * 1.03F + 0.01F), alpha).uv2(light).endVertex();
    }
}
