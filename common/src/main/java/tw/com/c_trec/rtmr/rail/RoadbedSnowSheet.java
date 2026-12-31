package tw.com.c_trec.rtmr.rail;

import jp.ngt.ngtlib.math.NGTMath;
import jp.ngt.ngtlib.renderer.IRenderer;
import jp.ngt.rtm.modelpack.state.ResourceStateRail;
import jp.ngt.rtm.rail.RenderRailBlock;
import jp.ngt.rtm.rail.TileEntityLargeRailBase;
import jp.ngt.rtm.rail.TileEntityLargeRailCore;
import jp.ngt.rtm.rail.util.RailMap;
import jp.ngt.rtm.render.RailRenderGeometry;
import jp.ngt.rtm.render.RailRenderGeometryFactory;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;

import java.util.ArrayList;
import java.util.List;

/**
 * The snow of one rail on its ballast or on the closed bed of its model, at one height of the rail's own frame, so it
 * follows slope and cant, and closed at the sides where it ends: on ballast a flat sheet per snowy block, on a bed of the
 * model strips that end where the bed does ({@link SnowStrips}), since blocks reach beyond it. Heights are above the bottom of the
 * rail block, where the roadbed's own height is counted from too.
 */
@Environment(EnvType.CLIENT)
final class RoadbedSnowSheet extends RoadbedSnowLayer {
    /**
     * just above the sleepers and the ballast of the packs, away from the heights their tops are often at, where a sheet
     * flickers (0.125: sleepers and the rail foot, 0.136 to 0.14: raised sleeper ends and planks), and well below the top of
     * the rail heads (0.25)
     */
    static final float LOWEST_TOP = 0.144F;
    /** a sheet higher than this buries the rail heads */
    private static final float HIGHEST_TOP = 0.21F;
    /** above a high ballast */
    private static final float ABOVE_BALLAST = 0.01F;
    /** where the sides end on a bed that is part of the model: the usual top of such a bed at its edge */
    private static final float MODEL_BED = 0.06F;
    /** how far from its middle a segment of the model can be under a block */
    private static final double SEGMENT_REACH = 5.0D;

    private final TileEntityLargeRailCore core;
    private final RailMap[] maps;
    /** where the model is drawn, null until a block with patches needs it */
    private List<Segment> segments;
    private final float ballast;
    private final boolean hasBallast;
    private final float top;
    private final float depth;
    private final SnowStrips beside;

    RoadbedSnowSheet(ClientLevel level, TileEntityLargeRailCore core, RoadbedSnowState state, boolean terrainLight) {
        super(level, state, terrainLight);
        ResourceStateRail prop = core.getResourceState();
        this.core = core;
        this.maps = core.getAllRailMaps();
        this.top = top(prop);
        this.hasBallast = hasBallast(prop);
        this.ballast = this.hasBallast ? prop.blockHeight : 0.0F;
        this.depth = this.top - (this.hasBallast ? this.ballast : MODEL_BED);
        this.beside = state.sides.isWholeBed() ? SnowStrips.onBed(this, core, state.sides, this.top) : SnowStrips.beside(this, core, state.sides, this.top);
    }

    static boolean hasBallast(ResourceStateRail prop) {
        return prop.block != Blocks.AIR;
    }

    static float top(ResourceStateRail prop) {
        return hasBallast(prop) ? Math.max(LOWEST_TOP, prop.blockHeight + ABOVE_BALLAST) : LOWEST_TOP;
    }

    /** the rail heads stay above a sheet on this ballast */
    static boolean fits(ResourceStateRail prop) {
        return top(prop) <= HIGHEST_TOP;
    }

    @Override
    public void draw(IRenderer renderer, int x, int y, int z) {
        BlockPos pos = new BlockPos(x, y, z);
        this.beside.add(pos);
        if (!this.state.isSnowy(pos.asLong())) {
            if (this.patches != null && this.patches.block(ChunkPos.asLong(x, z)) != null) this.drawPatches(renderer, pos);
            return;
        }
        if (this.state.sides.isWholeBed()) return;
        float y0 = this.corner(x, z + 1).height, y1 = this.corner(x + 1, z + 1).height, y2 = this.corner(x + 1, z).height, y3 = this.corner(x, z).height;
        renderer.setBrightness(this.light(pos));

        renderer.setColor(255, 255, 255, 255);
        RenderRailBlock.topNormal(renderer, y0, y1, y2, y3);
        renderer.addVertexWithUV(x, y0, z + 1.0F, this.u0, this.v1);
        renderer.addVertexWithUV(x + 1.0F, y1, z + 1.0F, this.u1, this.v1);
        renderer.addVertexWithUV(x + 1.0F, y2, z, this.u1, this.v0);
        renderer.addVertexWithUV(x, y3, z, this.u0, this.v0);

        if (this.endsAt(pos.south())) {
            renderer.setNormal(0.0F, 0.0F, 1.0F);
            this.side(renderer, SHADE_Z, this.depth, x, y0, z + 1.0F, x + 1.0F, y1, z + 1.0F);
        }
        if (this.endsAt(pos.east())) {
            renderer.setNormal(1.0F, 0.0F, 0.0F);
            this.side(renderer, SHADE_X, this.depth, x + 1.0F, y1, z + 1.0F, x + 1.0F, y2, z);
        }
        if (this.endsAt(pos.north())) {
            renderer.setNormal(0.0F, 0.0F, -1.0F);
            this.side(renderer, SHADE_Z, this.depth, x + 1.0F, y2, z, x, y3, z);
        }
        if (this.endsAt(pos.west())) {
            renderer.setNormal(-1.0F, 0.0F, 0.0F);
            this.side(renderer, SHADE_X, this.depth, x, y3, z, x, y0, z + 1.0F);
        }
    }

    @Override
    public void finish(IRenderer renderer) {
        this.beside.draw(renderer);
    }

    // ---- where the snow thins out ----

    private void drawPatches(IRenderer renderer, BlockPos pos) {
        int x = pos.getX(), y = pos.getY(), z = pos.getZ();
        Corner[] sheet = {this.corner(x, z), this.corner(x + 1, z), this.corner(x, z + 1), this.corner(x + 1, z + 1)};
        double[] plane = new double[4];
        for (int i = 0; i < 4; ++i) plane[i] = sheet[i].height - this.top;
        if (this.hasBallast) {
            // the ballast itself, which on a slope is not parallel to the sheet
            if (!(this.level.getBlockEntity(pos) instanceof TileEntityLargeRailBase tile)) return;
            float[] drawn = tile.getBlockHeights(x, y, z, this.ballast, false);
            int[] corners = {3, 2, 0, 1};
            for (int i = 0; i < 4; ++i) plane[i] = y + drawn[corners[i]];
        }
        renderer.setColor(255, 255, 255, 255);
        RenderRailBlock.topNormal(renderer, sheet[2].height, sheet[3].height, sheet[1].height, sheet[0].height);
        List<Segment> under = this.segments().stream().filter(segment -> segment.isUnder(x + 0.5D, z + 0.5D, Mth.SQRT_OF_TWO / 2.0D)).toList();
        this.patches.draw(renderer, x, z, new Bed(x, z, plane, sheet, this.ballast, this.top, this.hasBallast, this.maps.length > 1, this.state.profile, under));
    }

    /** a segment of the model: its middle, the direction ahead and its number along the rail */
    private record Segment(double x, double z, double aheadX, double aheadZ, int number) {
        double ahead(double x, double z) {
            return (x - this.x) * this.aheadX + (z - this.z) * this.aheadZ;
        }

        /** to the left */
        double side(double x, double z) {
            return (x - this.x) * this.aheadZ - (z - this.z) * this.aheadX;
        }

        /** something within {@code radius} of the place can be on the segment */
        boolean isUnder(double x, double z, double radius) {
            return Math.abs(this.ahead(x, z)) <= RailBed.HALF_SEGMENT + radius && Math.abs(this.side(x, z)) < SEGMENT_REACH;
        }
    }

    private List<Segment> segments() {
        if (this.segments != null) return this.segments;
        this.segments = new ArrayList<>();
        int split = this.core.getRailRenderMinimumSplit();
        for (RailMap map : this.maps) {
            RailRenderGeometry geometry = RailRenderGeometryFactory.createRailRenderGeometry(map, 0.0D, 0.0D, split, this.core.getRailRenderEndOffset());
            if (!RailRenderGeometryFactory.isRailRenderGeometryValid(geometry, split)) continue;
            for (int i = 0; i < geometry.getPositions().length; ++i) {
                float[] p = geometry.getPositions()[i];
                double yaw = Math.toRadians(p[3]);
                this.segments.add(new Segment(p[0], p[2], Math.sin(yaw), Math.cos(yaw), geometry.getLogicalIndices()[i]));
            }
        }
        return this.segments;
    }

    /** ballast or the bed of the model, on one block; the corners are x0 z0, x1 z0, x0 z1, x1 z1 */
    private record Bed(int x, int z, double[] plane, Corner[] sheet, float bottom, float top, boolean hasBallast, boolean isTurnout, RailBed.Profile profile,
                       List<Segment> segments) implements SnowPatches.Ground {
        @Override
        public double plane(double x, double z) {
            return Mth.lerp2(x - this.x, z - this.z, this.plane[0], this.plane[1], this.plane[2], this.plane[3]);
        }

        @Override
        public float bed(double x, double z) {
            float model = this.profile == null ? Float.NaN : this.profile.at(this.side(x, z)) - this.bottom;
            return this.hasBallast && !(model > 0.0F) ? 0.0F : model;
        }

        /** how far to the left of the track; of the nearer one of a turnout, whose corners of a block can be beside either */
        private double side(double x, double z) {
            double nearest = Double.NaN;
            for (Segment segment : this.isTurnout ? this.segments : List.<Segment>of()) {
                if (Math.abs(segment.ahead(x, z)) > RailBed.HALF_SEGMENT) continue;
                double side = segment.side(x, z);
                if (Double.isNaN(nearest) || Math.abs(side) < Math.abs(nearest)) nearest = side;
            }
            return Double.isNaN(nearest) ? Mth.lerp2(x - this.x, z - this.z, this.sheet[0].side, this.sheet[1].side, this.sheet[2].side, this.sheet[3].side) : nearest;
        }

        @Override
        public float sleeper(double x, double z) {
            float highest = Float.NaN;
            for (Segment segment : this.profile == null ? List.<Segment>of() : this.segments) {
                double ahead = segment.ahead(x, z);
                if (Math.abs(ahead) > RailBed.HALF_SEGMENT) continue;
                float height = this.profile.standing(segment.number, segment.side(x, z), ahead);
                if (Float.isNaN(highest) || height > highest) highest = height;
            }
            return this.top - highest;
        }

        @Override
        public float full(double x, double z) {
            return (float) (Mth.lerp2(x - this.x, z - this.z, this.sheet[0].height, this.sheet[1].height, this.sheet[2].height, this.sheet[3].height) - this.plane(x, z));
        }
    }

    // ---- the plane of the sheet ----

    /** the sheet at the corner of a block: its height, and how far to the left of the track the corner is */
    private record Corner(float height, float side) {
    }

    /**
     * The sheet at the block corner x, z. The roadbed's own (TileEntityLargeRailBase#getBlockHeights) takes the
     * nearest sample of the rail, which on a long slope is off by more than the sheet lies above the sleepers; this one
     * goes on along the rail to the place beside the corner.
     */
    private Corner corner(int x, int z) {
        double nearest = Double.MAX_VALUE;
        Corner corner = null;
        for (RailMap map : this.maps) {
            int i = Math.max(0, map.getNearlestPoint(TileEntityLargeRailBase.SPLIT, x, z));
            double[] p = map.getRailPos(TileEntityLargeRailBase.SPLIT, i);
            double pz = p[0], px = p[1];
            double distance = (x - px) * (x - px) + (z - pz) * (z - pz);
            if (distance >= nearest) continue;
            nearest = distance;
            corner = this.corner(map, i, x, z);
        }
        return corner;
    }

    /** beside sample {@code i} of the map or between it and a neighbour of it */
    private Corner corner(RailMap map, int i, int x, int z) {
        int split = TileEntityLargeRailBase.SPLIT;
        double[] p = map.getRailPos(split, i);
        double pz = p[0], px = p[1];
        int next = i;
        double part = 0.0D;
        for (int j = Math.max(0, i - 1); j <= Math.min(split, i + 1); ++j) {
            double[] q = map.getRailPos(split, j);
            double dz = q[0] - pz, dx = q[1] - px, length = dx * dx + dz * dz;
            double along = length == 0.0D ? 0.0D : ((x - px) * dx + (z - pz) * dz) / length;
            if (along > part) {
                part = Math.min(1.0D, along);
                next = j;
            }
        }
        double[] q = map.getRailPos(split, next);
        double toZ = pz + (q[0] - pz) * part - z, toX = px + (q[1] - px) * part - x;
        double rail = map.getRailHeight(split, i) + (map.getRailHeight(split, next) - map.getRailHeight(split, i)) * part;
        float cant = map.getRailRoll(split, i) + (map.getRailRoll(split, next) - map.getRailRoll(split, i)) * (float) part;
        boolean left = NGTMath.wrapAngle((float) NGTMath.toDegrees(Math.atan2(toX, toZ)) - map.getRailYaw(split, i)) > 0.0F;
        double side = Math.sqrt(toX * toX + toZ * toZ) * (left ? -1.0D : 1.0D);
        return new Corner((float) (rail + NGTMath.sin(cant) * side) + this.top - RAIL_HEIGHT, (float) side);
    }

    /** also towards the snow of another rail, which hides the strip: that rail can go bare without this one compiled again */
    private boolean endsAt(BlockPos neighbour) {
        return !this.state.isSnowy(neighbour.asLong()) && !this.level.getBlockState(neighbour).isSolidRender(this.level, neighbour);
    }
}
