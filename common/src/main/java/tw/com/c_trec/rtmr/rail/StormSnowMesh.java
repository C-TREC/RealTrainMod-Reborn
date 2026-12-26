package tw.com.c_trec.rtmr.rail;

import jp.ngt.ngtlib.renderer.IRenderer;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

import java.util.Arrays;
import java.util.List;
import java.util.stream.IntStream;

/** The snow of one track as it is at one moment ({@link StormSnowBlanket}): the height of it at every frame, and the faces between them. */
@Environment(EnvType.CLIENT)
final class StormSnowMesh {
    /** where nothing goes on at the end of a rail the snow falls over this length, and is gone so far before the end */
    private static final float END_SLOPE = 0.75F, END = 0.25F;
    /** slopes this low would look like steps in the shade that blocks have */
    private static final double SOFTNESS = 0.4D;
    private static final float HIDDEN = 0.0001F;
    /** cells in the length of the texture */
    private static final int BLOCK = Math.round(1.0F / RailBed.HALF_SEGMENT);
    /** faces as long as that lie no farther from the track than this */
    private static final double STRAIGHT = 0.001D;

    private final StormSnowBlanket blanket;
    private final StormSnowTrack track;
    private final StormSnowShape shape;
    private final StormSnowState.Ends ends;
    private final float raised;
    /** by frame and point of the shape */
    private final float[][] heights;
    /** the frames where the snow makes room for the grooves of another track */
    private final boolean[] isFine;
    private final int[] allPoints;

    /** {@code raised}: rails of other cores that lie in the same place have their snow at another height */
    StormSnowMesh(StormSnowBlanket blanket, List<StormSnowCrossing> crossings, StormSnowState.Ends ends, int clock, float raised) {
        this.blanket = blanket;
        this.track = blanket.track;
        this.shape = blanket.shape;
        this.ends = ends;
        this.raised = raised;
        this.heights = new float[this.track.frames.length][];
        this.isFine = new boolean[this.heights.length];
        this.allPoints = IntStream.range(0, this.shape.xs.length).toArray();
        List<StormSnowCrossing> open = crossings.stream().filter(crossing -> crossing.hasGroove(clock)).toList();
        int cells = blanket.cells();
        for (int frame = 0; frame <= cells; ++frame) {
            // a bare cell is bare up to its ends
            int before = Math.max(0, frame - 1), after = Math.min(cells - 1, frame);
            int risen = Math.min(blanket.risen(before, clock), blanket.risen(after, clock)), filled = Math.min(blanket.filled(before, clock), blanket.filled(after, clock));
            float[] snow = this.covered(frame, this.shape.heights(risen, filled));
            for (StormSnowCrossing crossing : open) {
                float[] lower = risen == 0 ? snow : crossing.lower(blanket, frame, snow, clock);
                this.isFine[frame] |= lower != snow;
                snow = lower;
            }
            this.heights[frame] = snow;
        }
    }

    /** lower where the roadbed beside it is bare and towards an end */
    private float[] covered(int frame, float[] snow) {
        float[] cover = this.blanket.cover(frame);
        float end = this.endShare(frame);
        if (cover == null && end == 1.0F || snow == this.shape.floors) return snow;
        float[] covered = new float[snow.length];
        for (int i = 0; i < covered.length; ++i) covered[i] = Mth.lerp(cover == null ? end : end * cover[i], this.shape.floors[i], snow[i]);
        return covered;
    }

    private float endShare(int frame) {
        float along = this.track.frames[frame].along(), share = 1.0F;
        if (!this.ends.goesOnAtFirst()) share = StormSnowShape.smooth((along - this.track.frames[0].along() - END) / END_SLOPE);
        if (!this.ends.goesOnAtLast()) share *= StormSnowShape.smooth((this.track.frames[this.track.cells].along() - along - END) / END_SLOPE);
        return share;
    }

    // ---- the faces ----

    void draw(IRenderer renderer, SnowTexture texture) {
        for (int from = 0, to; from < this.track.cells; from = to) {
            to = this.end(from);
            if (!this.blanket.hasSnow(from)) continue;
            renderer.setBrightness(this.blanket.light(from));
            this.drawBetween(renderer, texture, from, to, this.isFine[from] || this.isFine[to] ? this.allPoints : this.shape.coarse);
        }
        if (this.ends.goesOnAtFirst()) this.drawEnd(renderer, texture, 0, 0);
        if (this.ends.goesOnAtLast()) this.drawEnd(renderer, texture, this.track.cells, this.track.cells - 1);
    }

    /** as far as the snow goes on as it is at the frame: a block, a segment of the model or a cell */
    private int end(int from) {
        float part = Mth.frac(this.track.frames[from].along());
        if (part == 0.0F && this.isEven(from, from + BLOCK) && this.isStraight(from, from + BLOCK)) return from + BLOCK;
        return from % 2 == 1 && this.isEven(from, from + 2) ? from + 2 : from + 1;
    }

    private boolean isEven(int from, int to) {
        if (to > this.track.cells) return false;
        for (int cell = from; cell < to; ++cell) {
            if (this.isFine[cell] || this.isFine[cell + 1] || this.blanket.light(cell) != this.blanket.light(from)) return false;
            if (this.heights[cell + 1] != this.heights[from] && !Arrays.equals(this.heights[cell + 1], this.heights[from])) return false;
        }
        return true;
    }

    private boolean isStraight(int from, int to) {
        SnowStrips.Section a = this.track.frames[from], b = this.track.frames[to];
        for (float side = -this.shape.width(); side <= this.shape.width(); side += 2.0F * this.shape.width()) {
            for (int frame = from + 1; frame < to; ++frame) {
                double part = (double) (frame - from) / (to - from);
                if (a.at(side, 0.0F).lerp(b.at(side, 0.0F), part).distanceToSqr(this.track.frames[frame].at(side, 0.0F)) > STRAIGHT * STRAIGHT) return false;
            }
        }
        return true;
    }

    private void drawBetween(IRenderer renderer, SnowTexture texture, int from, int to, int[] points) {
        float part = Mth.frac(this.track.frames[from].along());
        float vFrom = texture.v(part), vTo = texture.v(part + this.track.frames[to].along() - this.track.frames[from].along());
        for (int k = 0; k + 1 < points.length; ++k) {
            int i = points[k], j = points[k + 1];
            if (!this.shows(from, i) && !this.shows(from, j) && !this.shows(to, i) && !this.shows(to, j)) continue;
            float tile = this.shape.tiles[i];
            this.vertex(renderer, texture, to, points, k, tile, vTo);
            this.vertex(renderer, texture, to, points, k + 1, tile, vTo);
            this.vertex(renderer, texture, from, points, k + 1, tile, vFrom);
            this.vertex(renderer, texture, from, points, k, tile, vFrom);
        }
        if (!this.shape.endsOnGround) return;
        this.drawSide(renderer, texture, from, to, 0, vFrom, vTo);
        this.drawSide(renderer, texture, to, from, this.shape.xs.length - 1, vTo, vFrom);
    }

    private boolean shows(int frame, int point) {
        return this.heights[frame][point] > this.shape.floors[point] + HIDDEN;
    }

    private void vertex(IRenderer renderer, SnowTexture texture, int frame, int[] points, int k, float tile, float v) {
        SnowStrips.Section at = this.track.frames[frame];
        int point = points[k], right = points[Math.max(0, k - 1)], left = points[Math.min(points.length - 1, k + 1)];
        int before = Math.max(0, frame - 1), after = Math.min(this.track.cells, frame + 1);
        float x = this.shape.xs[point];
        double toLeft = (this.heights[frame][left] - this.heights[frame][right]) / (this.shape.xs[left] - this.shape.xs[right]);
        double ahead = (this.heights[after][point] - this.heights[before][point]) / this.track.frames[after].origin().distanceTo(this.track.frames[before].origin());
        Vec3 normal = at.up().subtract(at.left().scale(toLeft)).subtract(at.ahead().scale(ahead)).normalize();
        double blockShade = 255.0D * normal.y * normal.y + RoadbedSnowLayer.SHADE_X * normal.x * normal.x + RoadbedSnowLayer.SHADE_Z * normal.z * normal.z;
        int shade = Mth.clamp((int) Math.round(Mth.lerp(SOFTNESS, blockShade, 255.0D)), 0, 255);
        renderer.setColor(shade, shade, shade, 255);
        renderer.setNormal((float) normal.x, (float) normal.y, (float) normal.z);
        this.add(renderer, at.at(x, this.heights[frame][point] + this.raised), texture.u(x - tile), v);
    }

    /** closes the snow down to the ground where it ends beside the track; a is left of b as seen from outside */
    private void drawSide(IRenderer renderer, SnowTexture texture, int a, int b, int point, float vA, float vB) {
        if (!this.shows(a, point) && !this.shows(b, point)) return;
        Vec3 outwards = point == 0 ? this.track.frames[a].left().reverse() : this.track.frames[a].left();
        this.closeDown(renderer, texture, outwards, new Corner(a, point, vA), new Corner(b, point, vB), 0.0F, 0.0F);
    }

    /** to the snow of the rail that goes on there, which can be lower for a while */
    private void drawEnd(IRenderer renderer, SnowTexture texture, int frame, int cell) {
        if (!this.blanket.hasSnow(cell)) return;
        renderer.setBrightness(this.blanket.light(cell));
        boolean isFirst = frame == 0;
        int[] points = this.isFine[frame] ? this.allPoints : this.shape.coarse;
        for (int k = 0; k + 1 < points.length; ++k) {
            int i = points[k], j = points[k + 1];
            if (!this.shows(frame, i) && !this.shows(frame, j)) continue;
            int a = isFirst ? j : i, b = isFirst ? i : j;
            Vec3 ahead = this.track.frames[frame].ahead();
            this.closeDown(renderer, texture, isFirst ? ahead.reverse() : ahead, new Corner(frame, a, texture.v0()), new Corner(frame, b, texture.v0()), this.shape.floors[a], this.shape.floors[b]);
        }
    }

    private record Corner(int frame, int point, float v) {
    }

    private void closeDown(IRenderer renderer, SnowTexture texture, Vec3 outwards, Corner a, Corner b, float footA, float footB) {
        renderer.setColor(255, 255, 255, 255);
        renderer.setNormal((float) outwards.x, (float) outwards.y, (float) outwards.z);
        SnowStrips.Section atA = this.track.frames[a.frame], atB = this.track.frames[b.frame];
        float xA = this.shape.xs[a.point], xB = this.shape.xs[b.point];
        float topA = this.heights[a.frame][a.point] + this.raised, topB = this.heights[b.frame][b.point] + this.raised;
        this.add(renderer, atA.at(xA, topA), texture.u(0.0F), a.v);
        this.add(renderer, atA.at(xA, Math.min(footA, topA)), texture.u(topA - footA), a.v);
        this.add(renderer, atB.at(xB, Math.min(footB, topB)), texture.u(topB - footB), b.v);
        this.add(renderer, atB.at(xB, topB), texture.u(0.0F), b.v);
    }

    private void add(IRenderer renderer, Vec3 at, float u, float v) {
        renderer.addVertexWithUV((float) at.x, (float) at.y, (float) at.z, u, v);
    }
}
