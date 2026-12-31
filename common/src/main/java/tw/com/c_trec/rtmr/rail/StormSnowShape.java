package tw.com.c_trec.rtmr.rail;

import it.unimi.dsi.fastutil.floats.Float2FloatFunction;
import it.unimi.dsi.fastutil.floats.FloatRBTreeSet;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.util.Mth;

import java.util.Arrays;
import java.util.List;

/**
 * The cross sections of the snow a storm lays over a whole roadbed: level a little above the rail heads, and from beside
 * the rails on falling softly to the snow that is there anyway. Wheels cut a groove along each rail head into it. All
 * sections have the same points from right to left, x to the left of the track, heights above the bottom of the rail block.
 */
@Environment(EnvType.CLIENT)
final class StormSnowShape {
    /** the snow rises in so many steps, 0: none yet, and grooves fill up in so many, 0: as wheels leave them */
    static final int RISEN = 8, FILLED = 5;
    /** below the rail heads and above them, away from their height, where the snow would flicker with them */
    private static final float UNDER_HEADS = 0.02F, OVER_HEADS = 0.012F, BLANKET = 0.028F;
    /** the last steps, with the heads under snow */
    private static final int STEPS_OVER_HEADS = 2;
    /** what goes under the snow that is there anyway does so by this, and by less where it ends in it */
    private static final float SUNK = 0.02F, SUNK_END = 0.012F;
    /** level as far as this beside the outermost rail heads, and at least as far where there is little room */
    private static final float LEVEL = 0.4F, LEAST_LEVEL = 0.25F;
    /** from the centre: as far as the snow goes on a wide roadbed, and as far as sleepers do on a deck */
    private static final float WIDEST = 2.4F, SLEEPERS = 1.3F;
    /** a slope over less than this is steep */
    private static final float SLOPE = 0.65F;
    /** just under one layer of the game's snow */
    private static final float GROUND_SNOW = 0.118F;
    /** the snow at the bottom of a groove on a deck, about as high as sleepers */
    private static final float DECK_GROOVE = 0.15F;
    /** beside the head: where the side of a fresh groove begins, how wide it is, and where the snow squeezed out ends */
    private static final float FOOT = 0.02F, WALL = 0.12F, RIM_END = 0.27F;
    private static final float RIM = 0.012F;
    /** by how full a groove is: the part of its depth that is gone. The last one but one is a dip over the head */
    private static final float[] SHALLOWER = {0.0F, 0.2F, 0.4F, 0.6F, 0.9F, 1.0F};
    private static final float NARROWER = 0.4F;
    private static final float[] BESIDE_HEAD = {FOOT, 0.06F, 0.1F, FOOT + WALL, 0.19F, RIM_END};
    private static final float[] DOWN_SLOPE = {0.0F, 0.15F, 0.3F, 0.45F, 0.6F, 0.75F, 0.88F, 1.0F};
    /** points closer together than this are one */
    private static final float NARROWEST = 0.012F;
    /** between the points that are needed where another track crosses */
    private static final float FINE = 0.08F;
    /** where a floor has a step, the snow on it is as high as on the lower side */
    private static final float STEP = 0.03F;

    /** how the snow ends to one side: level until {@code level}, down to {@code end}; the ends are distances from the centre */
    private record Side(float level, float end) {
        /** 1 where it is level, 0 where it ends */
        float share(float x) {
            return 1.0F - smooth((x - this.level) / (this.end - this.level));
        }
    }

    private final List<RailHeads.Head> heads;
    private final Side right, left;
    /** the height of the level part before the first step and after the last one */
    private final float low, high;
    private final float headTop;
    private final float groove;
    final float[] xs;
    /** the points that are enough where no other track crosses, by index */
    final int[] coarse;
    /** where the snow would be without a storm, out of sight a little under what is there */
    final float[] floors;
    /** by point: what the slopes end in, and the part of the height above it that is left there */
    private final float[] feet, shares;
    /** the texture of the face to the left of the point begins at this x */
    final float[] tiles;
    /** by {@link #RISEN} and {@link #FILLED} */
    private final float[][] sections = new float[(RISEN + 1) * (FILLED + 1)][];
    /** the ends stand on the ground and not in snow of the roadbed */
    final boolean endsOnGround;

    /** {@code surface}: the snow that is there anyway; {@code foot}: what the slopes end in */
    private StormSnowShape(List<RailHeads.Head> heads, Side right, Side left, float low, float groove, Float2FloatFunction surface, Float2FloatFunction foot, float[] kinks, boolean endsOnGround) {
        this.heads = heads;
        this.right = right;
        this.left = left;
        this.low = low;
        this.groove = groove;
        this.endsOnGround = endsOnGround;
        this.headTop = highest(heads);
        this.high = this.headTop + BLANKET;
        float[] needed = this.needed(kinks);
        this.xs = this.fine(needed);
        this.coarse = new int[needed.length];
        for (int i = 0, k = 0; i < this.xs.length; ++i) {
            if (k < needed.length && this.xs[i] == needed[k]) this.coarse[k++] = i;
        }
        int n = this.xs.length;
        this.floors = new float[n];
        this.feet = new float[n];
        this.shares = new float[n];
        this.tiles = new float[n];
        for (int i = 0; i < n; ++i) {
            float x = this.xs[i];
            this.floors[i] = surface.get(x) - SUNK;
            this.feet[i] = foot.get(x);
            this.shares[i] = x < 0.0F ? right.share(-x) : left.share(x);
        }
        this.layTexture();
    }

    static StormSnowShape onSheet(RailHeads rails, RailSides sides, float halfWidth, float sheet) {
        Side right = onSheet(rails, sides, halfWidth, -1), left = onSheet(rails, sides, halfWidth, 1);
        Float2FloatFunction surface = x -> {
            float beside = Math.abs(x) <= halfWidth && !sides.isWholeBed() ? Float.NaN : SnowStrips.surface(sides, sheet, x);
            return Float.isNaN(beside) ? sheet : beside;
        };
        float widest = Math.max(right.end, left.end);
        boolean onGround = widest <= halfWidth;
        Float2FloatFunction foot = onGround && halfWidth <= WIDEST ? x -> GROUND_SNOW : x -> surface.get(x) - SUNK_END;
        float[] kinks = new float[2 * sides.ground().size()];
        for (int i = 0; i < sides.ground().size(); ++i) {
            kinks[2 * i] = sides.ground().get(i).x0();
            kinks[2 * i + 1] = sides.ground().get(i).x1();
        }
        return new StormSnowShape(rails.heads(), right, left, sheet, sheet - SUNK, surface, foot, kinks, onGround);
    }

    /** {@code sign}: to the right or to the left */
    private static Side onSheet(RailHeads rails, RailSides sides, float halfWidth, int sign) {
        float ground = sides.isWholeBed() ? 0.0F : halfWidth;
        for (RailSides.Ground piece : sides.ground()) ground = Math.max(ground, sign > 0 ? piece.x1() : -piece.x0());
        return side(rails, Math.min(WIDEST, ground), 0.0F, sign);
    }

    static StormSnowShape onDeck(RailHeads rails, RailDeck deck) {
        List<RailDeck.Strip> strips = deck.strips();
        float x0 = strips.get(0).x0(), x1 = strips.get(strips.size() - 1).x1();
        Side right = side(rails, -x0, SLEEPERS, -1), left = side(rails, x1, SLEEPERS, 1);
        Float2FloatFunction surface = x -> {
            float lowest = Float.MAX_VALUE;
            for (RailDeck.Strip strip : strips) {
                if (x >= strip.x0() - STEP && x <= strip.x1() + STEP) lowest = Math.min(lowest, strip.y());
            }
            return SnowStrips.THICKNESS + (lowest == Float.MAX_VALUE ? x < 0.0F ? strips.get(0).y() : strips.get(strips.size() - 1).y() : lowest);
        };
        float footRight = surface.get(x0) - SUNK_END, footLeft = surface.get(x1) - SUNK_END;
        float low = SnowStrips.THICKNESS + (float) strips.stream().mapToDouble(RailDeck.Strip::y).min().orElse(0.0D);
        return new StormSnowShape(rails.heads(), right, left, low, DECK_GROOVE, surface, x -> x < 0.0F ? footRight : footLeft, new float[0], false);
    }

    /** {@code level}: from the centre, to be covered evenly when there is room */
    private static Side side(RailHeads rails, float end, float level, int sign) {
        float outermost = 0.0F;
        for (RailHeads.Head head : rails.heads()) outermost = Math.max(outermost, sign > 0 ? head.x1() : -head.x0());
        float last = Math.max(end, outermost + LEAST_LEVEL + STEP), wanted = Math.max(outermost + LEVEL, level);
        return new Side(Math.max(outermost + LEAST_LEVEL, Math.min(wanted, last - SLOPE)), last);
    }

    private static float highest(List<RailHeads.Head> heads) {
        return (float) heads.stream().mapToDouble(RailHeads.Head::top).max().orElse(0.0D);
    }

    static float smooth(float part) {
        float t = Mth.clamp(part, 0.0F, 1.0F);
        return t * t * (3.0F - 2.0F * t);
    }

    // ---- the points ----

    /** in order: both ends, the slopes with the kinks of what they lie on, and the grooves */
    private float[] needed(float[] kinks) {
        FloatRBTreeSet points = new FloatRBTreeSet();
        for (float part : DOWN_SLOPE) {
            points.add(-Mth.lerp(part, this.right.level, this.right.end));
            points.add(Mth.lerp(part, this.left.level, this.left.end));
        }
        for (RailHeads.Head head : this.heads) {
            // inside of the head
            points.add(head.middle() - 0.6F * head.halfWidth());
            points.add(head.middle() + 0.6F * head.halfWidth());
            for (float beside : BESIDE_HEAD) {
                points.add(head.x0() - beside);
                points.add(head.x1() + beside);
            }
        }
        for (float kink : kinks) {
            if (kink < -this.right.level || kink > this.left.level) points.add(kink);
        }
        float[] kept = new float[points.size()];
        int n = 0;
        for (float x : points) {
            if (x < -this.right.end || x > this.left.end) continue;
            if (n > 0 && x - kept[n - 1] < NARROWEST) {
                if (x == this.left.end) kept[n - 1] = x;
                continue;
            }
            kept[n++] = x;
        }
        return Arrays.copyOf(kept, n);
    }

    private float[] fine(float[] needed) {
        FloatRBTreeSet points = new FloatRBTreeSet(needed);
        for (int i = 0; i + 1 < needed.length; ++i) {
            int parts = Mth.ceil((needed[i + 1] - needed[i]) / FINE);
            for (int k = 1; k < parts; ++k) points.add(Mth.lerp((float) k / parts, needed[i], needed[i + 1]));
        }
        return points.toFloatArray();
    }

    /** one piece of texture is a block wide at most */
    private void layTexture() {
        float begin = this.xs[0];
        for (int k = 0; k + 1 < this.coarse.length; ++k) {
            if (this.xs[this.coarse[k + 1]] - begin > 1.0F) begin = this.xs[this.coarse[k]];
            for (int i = this.coarse[k]; i < this.coarse[k + 1]; ++i) this.tiles[i] = begin;
        }
    }

    float width() {
        return Math.max(this.right.end, this.left.end);
    }

    /** how far from the centre a groove reaches */
    float grooves() {
        return (float) this.heads.stream().mapToDouble(head -> Math.max(-head.x0(), head.x1()) + RIM_END).max().orElse(0.0D);
    }

    // ---- the heights ----

    /** the height of the level part */
    private float level(int risen) {
        int under = RISEN - STEPS_OVER_HEADS;
        if (risen <= under) return Mth.lerp((float) risen / under, this.low, this.headTop - UNDER_HEADS);
        return risen == RISEN ? this.high : this.headTop + OVER_HEADS;
    }

    /** by point, not to be changed; the points that are not {@link #coarse} lie straight between those that are */
    float[] heights(int risen, int filled) {
        if (risen == 0) return this.floors;
        int index = risen * (FILLED + 1) + filled;
        if (this.sections[index] != null) return this.sections[index];
        float[] heights = new float[this.xs.length];
        float level = this.level(risen);
        for (int i : this.coarse) heights[i] = this.cut(this.xs[i], this.feet[i] + (level - this.feet[i]) * this.shares[i], filled, 0.0F);
        for (int k = 0; k + 1 < this.coarse.length; ++k) {
            int a = this.coarse[k], b = this.coarse[k + 1];
            for (int i = a + 1; i < b; ++i) heights[i] = Mth.lerp((this.xs[i] - this.xs[a]) / (this.xs[b] - this.xs[a]), heights[a], heights[b]);
        }
        return this.sections[index] = heights;
    }

    /** the snow in a groove that is wider by {@code wider} to either side, or {@link Float#NaN} beside all of them */
    float inGroove(float x, int risen, int filled, float wider) {
        float level = this.level(risen), height = this.cut(x, level, filled, wider);
        return height < level ? height : Float.NaN;
    }

    /** what is left of the snow of the height {@code height} at x */
    private float cut(float x, float height, int filled, float wider) {
        if (filled == FILLED) return height;
        float shallower = SHALLOWER[filled], bottom = Mth.lerp(shallower, Math.min(this.groove, height), height);
        float lowest = height, rim = height;
        for (RailHeads.Head head : this.heads) {
            float beside = Math.abs(x - head.middle()) - head.halfWidth() - wider;
            float share = smooth((beside - FOOT * (1.0F - shallower)) / (WALL * (1.0F - NARROWER * shallower)));
            if (share < 1.0F) lowest = Math.min(lowest, Mth.lerp(share, bottom, height));
            else if (beside < RIM_END) rim = Math.max(rim, height + RIM * (1.0F - shallower) * Math.min(1.0F, (height - bottom) / WALL) * smooth((RIM_END - beside) / (RIM_END - FOOT - WALL)));
        }
        return lowest < height ? lowest : rim;
    }
}
