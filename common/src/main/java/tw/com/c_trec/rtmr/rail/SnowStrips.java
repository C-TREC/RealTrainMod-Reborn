package tw.com.c_trec.rtmr.rail;

import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import jp.ngt.ngtlib.renderer.IRenderer;
import jp.ngt.rtm.rail.TileEntityLargeRailBase;
import jp.ngt.rtm.rail.TileEntityLargeRailCore;
import jp.ngt.rtm.rail.util.RailMap;
import jp.ngt.rtm.rail.util.RailPosition;
import jp.ngt.rtm.render.RailRenderGeometry;
import jp.ngt.rtm.render.RailRenderGeometryFactory;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;

/**
 * Snow in strips laid along a rail in the places and at the angles the model's own segments are drawn at: on a deck
 * ({@link RailDeck}), on a bed of the model's own and on what the model has beside the roadbed ({@link RailSides}). Each piece of it is white or not with
 * the rail block it lies on, beside the roadbed with the nearest one.
 */
@Environment(EnvType.CLIENT)
final class SnowStrips {
    static final float THICKNESS = 0.016F;
    /** between the snow of models that overlap (parallel tracks, the tracks of a turnout, rails that join) */
    private static final float APART = 0.001F;
    /** the same on beds: all layers have to fit between the sleepers and the plates that hold the rails (from 0.149) */
    private static final float APART_ON_BED = 0.0004F;
    private static final int LAYERS = 7;
    /** a cut closer to the edge of a strip than this is not made */
    private static final float NARROWEST = 0.05F;
    /** the sides of the snow go into the ground by this */
    private static final float SUNK = 0.01F;
    /** beside the roadbed snow is filled up to this far below the sheet, so that the sheet lies above it in every layer, */
    private static final float BELOW_SHEET = THICKNESS + LAYERS * APART + 0.001F;
    /** and gets thinner down a slope until the ground is this deep */
    private static final float THIN_FROM = 0.3F;
    /** two segments as one: they are no farther from straight than this as far to the side as snow goes */
    private static final double STRAIGHT = 0.001D;
    /** in place of a light: a rail block without snow, no rail block */
    private static final int BARE = -1;
    private static final int NONE = -2;
    /** the block of another rail that carries no snow, a crossing */
    private static final int OTHERS = -3;
    /** where on a piece it is looked for snowy blocks, along and across the track */
    private static final int SAMPLES_ALONG = 3, SAMPLES_ACROSS = 5;
    /** the corners of a piece are looked at this part of the way to its middle: on the border of two blocks they are in either */
    private static final double CORNER_INSET = 0.02D;

    /** what the snow does at a side of a piece */
    private enum End {
        /** a side that shows */
        OPEN,
        /** none shows */
        HIDDEN,
        /** the piece beside this one in the list goes on from here */
        JOINED
    }

    /** across the track at one place: the ground, how much thicker than {@link #THICKNESS} the snow on it is, where a side of it ends */
    private record Edge(float x, float ground, float extra, float foot) {
        static Edge between(Edge a, Edge b, float x) {
            float part = (x - a.x) / (b.x - a.x);
            return new Edge(x, Mth.lerp(part, a.ground, b.ground), Mth.lerp(part, a.extra, b.extra), Mth.lerp(part, a.foot, b.foot));
        }
    }

    /** no wider than a block, so the texture is as large as on the ground */
    private record Piece(Edge edge0, Edge edge1, float u0, float u1, End end0, End end1) {
        /** between the two sections */
        Vec3 middle(Section from, Section to) {
            float x = (this.edge0.x + this.edge1.x) / 2.0F, y = (this.edge0.ground + this.edge1.ground) / 2.0F;
            return from.at(x, y).lerp(to.at(x, y), 0.5D);
        }

        boolean isLevel() {
            return this.edge0.ground + this.edge0.extra == this.edge1.ground + this.edge1.extra;
        }
    }

    /** the rail at one place: where the model's origin is, its axes to the left, up and ahead, and how many blocks along the rail it is */
    record Section(Vec3 origin, Vec3 left, Vec3 up, Vec3 ahead, float along) {
        /** {@code p}: x, y, z, yaw, pitch and roll of a segment of the model ({@link RailRenderGeometry}), the pitch negative uphill */
        static Section of(float[] p, double y, int index) {
            float yaw = p[3] * Mth.DEG_TO_RAD, pitch = -p[4] * Mth.DEG_TO_RAD, roll = p[5] * Mth.DEG_TO_RAD;
            double sinYaw = Math.sin(yaw), cosYaw = Math.cos(yaw), sinPitch = Math.sin(pitch), cosPitch = Math.cos(pitch);
            double sinRoll = Math.sin(roll), cosRoll = Math.cos(roll);
            Vec3 level = new Vec3(cosYaw, 0.0D, -sinYaw), upright = new Vec3(-sinYaw * sinPitch, cosPitch, -cosYaw * sinPitch);
            return new Section(new Vec3(p[0], y + p[1], p[2]), level.scale(cosRoll).add(upright.scale(sinRoll)), upright.scale(cosRoll).subtract(level.scale(sinRoll)),
                    new Vec3(sinYaw * cosPitch, sinPitch, cosYaw * cosPitch), index * 2.0F * RailBed.HALF_SEGMENT);
        }

        Section moved(float ahead) {
            return new Section(this.origin.add(this.ahead.scale(ahead)), this.left, this.up, this.ahead, this.along + ahead);
        }

        Vec3 at(float x, float y) {
            return new Vec3(this.origin.x + this.left.x * x + this.up.x * y, this.origin.y + this.left.y * x + this.up.y * y,
                    this.origin.z + this.left.z * x + this.up.z * y);
        }
    }

    private final RoadbedSnowLayer layer;
    private final TileEntityLargeRailCore core;
    /** the rail's own blocks have a snow of their own, and what is over them is hidden by it */
    private final boolean besideRoadbed;
    /** these are the full snow on the rail's own blocks too; only what thins out there is drawn block by block */
    private final boolean isOnBed;
    /** of the roadbed blocks */
    private final float halfWidth;
    private final List<Piece> pieces = new ArrayList<>();
    /** the columns of the rail's own blocks */
    private final LongOpenHashSet roadbed = new LongOpenHashSet();
    /** the light of the rail's own blocks that have snow, {@link #BARE} for the others, by column */
    private final Long2IntOpenHashMap lights = new Long2IntOpenHashMap();

    private SnowStrips(RoadbedSnowLayer layer, TileEntityLargeRailCore core, boolean besideRoadbed, boolean isOnBed) {
        this.layer = layer;
        this.core = core;
        this.besideRoadbed = besideRoadbed;
        this.isOnBed = isOnBed;
        this.halfWidth = core.getResourceState().getConfigSet().getConfig().ballastWidth * 0.5F;
        this.lights.defaultReturnValue(NONE);
    }

    static SnowStrips onDeck(RoadbedSnowLayer layer, TileEntityLargeRailCore core, RailDeck deck, RailSides sides) {
        SnowStrips strips = new SnowStrips(layer, core, false, false);
        for (RailDeck.Strip strip : deck.strips()) {
            strips.cut(new Edge(strip.x0(), strip.y(), 0.0F, strip.foot()), new Edge(strip.x1(), strip.y(), 0.0F, strip.foot()),
                    strip.openAt0() ? End.OPEN : End.HIDDEN, strip.openAt1() ? End.OPEN : End.HIDDEN);
        }
        strips.cutTops(sides);
        return strips;
    }

    /** beside a sheet whose top is this high */
    static SnowStrips beside(RoadbedSnowLayer layer, TileEntityLargeRailCore core, RailSides sides, float sheet) {
        SnowStrips strips = new SnowStrips(layer, core, true, false);
        List<RailSides.Ground> ground = sides.ground().stream().sorted(Comparator.comparingDouble(RailSides.Ground::x0)).toList();
        for (int i = 0; i < ground.size(); ++i) {
            RailSides.Ground piece = ground.get(i);
            boolean joined0 = i > 0 && ground.get(i - 1).x1() == piece.x0(), joined1 = i + 1 < ground.size() && ground.get(i + 1).x0() == piece.x1();
            // the inner end is under the sheet
            strips.cut(onGround(piece.x0(), piece.y0(), sheet), onGround(piece.x1(), piece.y1(), sheet),
                    joined0 ? End.JOINED : piece.x0() < 0.0F ? End.OPEN : End.HIDDEN, joined1 ? End.JOINED : piece.x1() > 0.0F ? End.OPEN : End.HIDDEN);
        }
        strips.cutTops(sides);
        return strips;
    }

    /** all of the bed of a model, as high as a sheet is */
    static SnowStrips onBed(RoadbedSnowLayer layer, TileEntityLargeRailCore core, RailSides bed, float sheet) {
        SnowStrips strips = new SnowStrips(layer, core, true, true);
        List<RailSides.Ground> ground = bed.ground();
        for (int i = 0; i < ground.size(); ++i) {
            RailSides.Ground piece = ground.get(i);
            boolean joined0 = i > 0 && ground.get(i - 1).x1() == piece.x0(), joined1 = i + 1 < ground.size() && ground.get(i + 1).x0() == piece.x1();
            strips.cut(onBed(piece.x0(), piece.y0(), sheet), onBed(piece.x1(), piece.y1(), sheet), joined0 ? End.JOINED : End.OPEN, joined1 ? End.JOINED : End.OPEN);
        }
        strips.cutTops(bed);
        return strips;
    }

    /** level over all that counts as a bed, so that sleepers stay under it, and thinner down a slope; above what thins out at the height of the sheet */
    private static Edge onBed(float x, float y, float sheet) {
        float extra = Math.max(0.0F, sheet + APART_ON_BED - THICKNESS - y) * Mth.clamp((y + THIN_FROM) / (RailBed.LOWEST_BED + THIN_FROM), 0.0F, 1.0F);
        return new Edge(x, y, extra, y - SUNK);
    }

    private static Edge onGround(float x, float y, float sheet) {
        float extra = Math.max(0.0F, sheet - BELOW_SHEET - y) * Mth.clamp(1.0F + y / THIN_FROM, 0.0F, 1.0F);
        return new Edge(x, y, extra, y - SUNK);
    }

    /** the top of the snow beside a sheet that is this high or in its place, at one place across the track; NaN where there is no ground */
    static float surface(RailSides sides, float sheet, float x) {
        for (RailSides.Ground piece : sides.ground()) {
            if (x < piece.x0() || x > piece.x1()) continue;
            Edge at = sides.isWholeBed() ? Edge.between(onBed(piece.x0(), piece.y0(), sheet), onBed(piece.x1(), piece.y1(), sheet), x)
                    : Edge.between(onGround(piece.x0(), piece.y0(), sheet), onGround(piece.x1(), piece.y1(), sheet), x);
            return at.ground + at.extra + THICKNESS;
        }
        return Float.NaN;
    }

    private void cutTops(RailSides sides) {
        for (RailSides.Top top : sides.tops()) {
            this.cut(new Edge(top.x0(), top.y(), 0.0F, top.y() - SUNK), new Edge(top.x1(), top.y(), 0.0F, top.y() - SUNK), End.OPEN, End.OPEN);
        }
    }

    /** where the blocks of a straight track end */
    private void cut(Edge edge0, Edge edge1, End end0, End end1) {
        Edge from = edge0;
        while (from.x < edge1.x) {
            float block = Mth.floor(from.x + NARROWEST + 0.5F) - 0.5F;
            Edge to = block + 1.0F > edge1.x - NARROWEST ? edge1 : Edge.between(edge0, edge1, block + 1.0F);
            this.pieces.add(new Piece(from, to, this.layer.u(from.x - block), this.layer.u(to.x - block), from == edge0 ? end0 : End.JOINED, to == edge1 ? end1 : End.JOINED));
            from = to;
        }
    }

    /** one of the rail's own blocks */
    void add(BlockPos pos) {
        long column = ChunkPos.asLong(pos.getX(), pos.getZ());
        this.roadbed.add(column);
        this.lights.put(column, this.layer.state.isSnowy(pos.asLong()) ? this.layer.light(pos) : BARE);
    }

    /** after the last block */
    void draw(IRenderer renderer) {
        // other layers for all neighbours less than LAYERS blocks away along x or z, and for each track of a turnout
        int layer = this.core.getBlockPos().getX() + 2 * this.core.getBlockPos().getZ();
        for (RailMap map : this.core.getAllRailMaps()) this.drawAlong(renderer, map, THICKNESS + Math.floorMod(layer++, LAYERS) * (this.isOnBed ? APART_ON_BED : APART));
    }

    private void drawAlong(IRenderer renderer, RailMap map, float thickness) {
        RailRenderGeometry geometry = RailRenderGeometryFactory.createRailRenderGeometry(map, 0.0D, 0.0D, this.core.getRailRenderMinimumSplit(), this.core.getRailRenderEndOffset());
        if (!RailRenderGeometryFactory.isRailRenderGeometryValid(geometry, this.core.getRailRenderMinimumSplit()) || geometry.getPositions().length == 0) return;
        Section[] sections = this.sections(geometry);
        int count = sections.length - 1;
        int[][] found = new int[count][];
        for (int i = 0; i < count; ++i) found[i] = this.lightsBetween(sections[i], sections[i + 1]);
        for (int i = 0, end; i < count; i = end) {
            end = i + 1;
            if (end < count && Arrays.equals(found[i], found[end]) && isStraight(sections[i], sections[end], sections[end + 1])) ++end;
            this.drawSegment(renderer, sections[i], sections[end], thickness, i == 0 ? null : found[i - 1], found[i], end == count ? null : found[end]);
            for (int part = i; part < end && this.layer.patches != null; ++part) this.drawPatches(renderer, sections[part], sections[part + 1], thickness, found[part]);
        }
    }

    /** from the start of a block to its end without a bend in the middle, so one face shows the same as two */
    private static boolean isStraight(Section from, Section middle, Section to) {
        if (Mth.frac(from.along) != 0.0F || to.along - from.along != 1.0F) return false;
        for (float side = -RailSides.HALF_WIDTH; side <= RailSides.HALF_WIDTH; side += 2.0F * RailSides.HALF_WIDTH) {
            if (from.at(side, 0.0F).lerp(to.at(side, 0.0F), 0.5D).distanceToSqr(middle.at(side, 0.0F)) > STRAIGHT * STRAIGHT) return false;
        }
        return true;
    }

    /** the origins of the model's segments and both its ends: the first and the last segment go on by half their length */
    private Section[] sections(RailRenderGeometry geometry) {
        RailPosition start = this.core.getRailPositions()[0];
        double y = this.core.getBlockPos().getY() + start.posY - start.blockY - RoadbedSnowLayer.RAIL_HEIGHT;
        float[][] positions = geometry.getPositions();
        Section[] sections = new Section[positions.length + 2];
        for (int i = 0; i < positions.length; ++i) sections[i + 1] = Section.of(positions[i], y, geometry.getLogicalIndices()[i]);
        sections[0] = sections[1].moved(-RailBed.HALF_SEGMENT);
        sections[positions.length + 1] = sections[positions.length].moved(RailBed.HALF_SEGMENT);
        return sections;
    }

    /** for each piece between the two sections the light it has, {@link #BARE} without snow, or {@link #NONE} where nothing is to be drawn */
    private int[] lightsBetween(Section from, Section to) {
        int[] found = new int[this.pieces.size()];
        for (int i = 0; i < found.length; ++i) {
            Piece piece = this.pieces.get(i);
            if (this.isOnBed) found[i] = this.lightOnBed(piece, from, to);
            else found[i] = this.besideRoadbed && this.isOverRoadbed(piece, from, to) ? NONE : this.lights.get(this.nearestColumn(piece, from, to));
        }
        return found;
    }

    private int lightOnBed(Piece piece, Section from, Section to) {
        if (Math.abs(piece.edge0.x + piece.edge1.x) / 2.0F <= this.halfWidth && this.isOnBareRail(piece.middle(from, to))) return OTHERS;
        int light = this.lights.get(this.nearestColumn(piece, from, to));
        // the snow that thins out leaves the snowy blocks to these pieces, which then have to cover all of them
        if (light != BARE || this.layer.patches == null) return light;
        for (int i = 0; i < SAMPLES_ALONG * SAMPLES_ACROSS; ++i) {
            float x = Mth.lerp((float) (i % SAMPLES_ACROSS) / (SAMPLES_ACROSS - 1), piece.edge0.x, piece.edge1.x);
            Vec3 at = from.at(x, 0.0F).lerp(to.at(x, 0.0F), (double) (i / SAMPLES_ACROSS) / (SAMPLES_ALONG - 1));
            int there = this.lights.get(ChunkPos.asLong(Mth.floor(at.x), Mth.floor(at.z)));
            if (there >= 0) return there;
        }
        return light;
    }

    /** where rails overlap a block belongs to one of them, and that one decides about it */
    private boolean isOnBareRail(Vec3 at) {
        int x = Mth.floor(at.x), z = Mth.floor(at.z);
        if (this.roadbed.contains(ChunkPos.asLong(x, z))) return false;
        for (int dy = 0; dy >= -1; --dy) {
            if (!(this.layer.level.getBlockEntity(new BlockPos(x, Mth.floor(at.y + 0.5D) + dy, z)) instanceof TileEntityLargeRailBase block)) continue;
            TileEntityLargeRailCore other = block.getRailCore();
            if (other == null || other == this.core) return false;
            RoadbedSnowState.Bed bed = RoadbedSnow.bed(other);
            this.layer.state.others.put(other, bed);
            return bed == RoadbedSnowState.Bed.CARRIES_NONE || bed == RoadbedSnowState.Bed.NO_ROADBED;
        }
        return false;
    }

    private boolean isOverRoadbed(Piece piece, Section from, Section to) {
        // a top stands far above the sheet
        if (piece.edge0.ground > RailBed.CEILING) return false;
        Vec3 middle = piece.middle(from, to);
        for (Edge edge : List.of(piece.edge0, piece.edge1)) {
            for (Section section : List.of(from, to)) {
                Vec3 corner = section.at(edge.x, edge.ground).lerp(middle, CORNER_INSET);
                if (!this.roadbed.contains(ChunkPos.asLong(Mth.floor(corner.x), Mth.floor(corner.z)))) return false;
            }
        }
        return true;
    }

    /** of the rail's own blocks; the one the piece is over when none is near */
    private long nearestColumn(Piece piece, Section from, Section to) {
        Vec3 middle = piece.middle(from, to);
        long column = ChunkPos.asLong(Mth.floor(middle.x), Mth.floor(middle.z));
        if (this.roadbed.contains(column)) return column;
        // straight across to the edge of the roadbed, from where the nearest one is not far
        float side = (piece.edge0.x + piece.edge1.x) / 2.0F, edge = Math.max(0.0F, this.halfWidth - 0.5F), onRoadbed = Mth.clamp(side, -edge, edge);
        Vec3 at = from.at(onRoadbed, 0.0F).lerp(to.at(onRoadbed, 0.0F), 0.5D);
        int blockX = Mth.floor(at.x), blockZ = Mth.floor(at.z);
        double nearest = Double.MAX_VALUE;
        for (int ring = 0; ring <= SnowPatches.REACH && nearest == Double.MAX_VALUE; ++ring) {
            for (int dx = -ring; dx <= ring; ++dx) {
                for (int dz = -ring; dz <= ring; dz += Math.abs(dx) == ring ? 1 : 2 * ring) {
                    long there = ChunkPos.asLong(blockX + dx, blockZ + dz);
                    double distance = Mth.square(blockX + dx + 0.5D - at.x) + Mth.square(blockZ + dz + 0.5D - at.z);
                    if (distance >= nearest || !this.roadbed.contains(there)) continue;
                    nearest = distance;
                    column = there;
                }
            }
        }
        return column;
    }

    private void drawSegment(IRenderer renderer, Section from, Section to, float thickness, int[] before, int[] here, int[] ahead) {
        float part = from.along - Mth.floor(from.along);
        float vFrom = this.layer.v(part), vTo = this.layer.v(part + to.along - from.along);
        for (int i = 0; i < here.length; ++i) {
            if (here[i] < 0) continue;
            Piece piece = this.pieces.get(i);
            Edge edge0 = piece.edge0, edge1 = piece.edge1;
            float top0 = edge0.ground + edge0.extra + thickness, top1 = edge1.ground + edge1.extra + thickness, depth0 = top0 - edge0.foot, depth1 = top1 - edge1.foot;
            Vec3 a = from.at(edge0.x, top0), b = to.at(edge0.x, top0), c = to.at(edge1.x, top1), d = from.at(edge1.x, top1);
            renderer.setBrightness(here[i]);
            Vec3 up = this.shadeTop(renderer, piece, from);
            renderer.setNormal((float) up.x, (float) up.y, (float) up.z);
            renderer.addVertexWithUV((float) b.x, (float) b.y, (float) b.z, piece.u0, vTo);
            renderer.addVertexWithUV((float) c.x, (float) c.y, (float) c.z, piece.u1, vTo);
            renderer.addVertexWithUV((float) d.x, (float) d.y, (float) d.z, piece.u1, vFrom);
            renderer.addVertexWithUV((float) a.x, (float) a.y, (float) a.z, piece.u0, vFrom);

            Vec3 left = from.left;
            if (shows(piece.end1, here, i + 1)) this.side(renderer, left, depth1, depth1, c, d);
            if (shows(piece.end0, here, i - 1)) this.side(renderer, left.reverse(), depth0, depth0, a, b);
            if (!goesOn(ahead, i)) this.side(renderer, to.ahead, depth0, depth1, b, c);
            if (!goesOn(before, i)) this.side(renderer, from.ahead.reverse(), depth1, depth0, d, a);
        }
    }

    private static boolean shows(End end, int[] lights, int neighbour) {
        return end == End.OPEN || end == End.JOINED && !goesOn(lights, neighbour);
    }

    /** the snow does, or is under that of the roadbed */
    private static boolean goesOn(int[] lights, int piece) {
        return lights != null && (lights[piece] >= 0 || lights[piece] == NONE);
    }

    /** sets the colour of the top of the piece, a slope as dark as the game draws a face that leans so far; returns its normal */
    private Vec3 shadeTop(IRenderer renderer, Piece piece, Section at) {
        if (piece.isLevel()) {
            renderer.setColor(255, 255, 255, 255);
            return at.up;
        }
        Edge edge0 = piece.edge0, edge1 = piece.edge1;
        double rise = edge1.ground + edge1.extra - edge0.ground - edge0.extra;
        Vec3 normal = at.up.scale(edge1.x - edge0.x).subtract(at.left.scale(rise)).normalize();
        int shade = (int) (255.0D * normal.y * normal.y + RoadbedSnowLayer.SHADE_X * normal.x * normal.x + RoadbedSnowLayer.SHADE_Z * normal.z * normal.z);
        renderer.setColor(shade, shade, shade, 255);
        return normal;
    }

    /** on the pieces without snow whose block it thins out on */
    private void drawPatches(IRenderer renderer, Section from, Section to, float thickness, int[] here) {
        for (int i = 0; i < here.length; ++i) {
            if (here[i] != BARE) continue;
            Piece piece = this.pieces.get(i);
            BlockPos block = this.layer.patches.block(this.nearestColumn(piece, from, to));
            if (block == null) continue;
            Edge edge0 = piece.edge0, edge1 = piece.edge1;
            Vec3[] outline = {to.at(edge0.x, edge0.ground), to.at(edge1.x, edge1.ground), from.at(edge1.x, edge1.ground), from.at(edge0.x, edge0.ground)};
            Vec3 up = this.shadeTop(renderer, piece, from);
            renderer.setNormal((float) up.x, (float) up.y, (float) up.z);
            this.layer.patches.draw(renderer, outline, new Floor(outline, (edge0.ground + edge1.ground) / 2.0F, thickness, edge0.extra, edge1.extra), block, this.roadbed, this.besideRoadbed);
        }
    }

    /** one piece of the ground, with it as the plane; the snow of models that overlap lies apart where it thins out too */
    private record Floor(Vec3[] outline, float bottom, float thickness, float extra0, float extra1) implements SnowPatches.Ground {
        @Override
        public double plane(double x, double z) {
            Vec2 place = this.place(x, z);
            return Mth.lerp2(place.x, place.y, this.outline[3].y, this.outline[2].y, this.outline[0].y, this.outline[1].y) + this.thickness - THICKNESS;
        }

        /** where between the four corners x, z is, 0 to 1 to the side and ahead */
        private Vec2 place(double x, double z) {
            Vec3 b = this.outline[0], c = this.outline[1], d = this.outline[2], a = this.outline[3];
            double side = 0.5D, ahead = 0.5D;
            // exact after one step when the piece is a parallelogram
            for (int step = 0; step < 3; ++step) {
                double sideX = Mth.lerp(ahead, d.x - a.x, c.x - b.x), sideZ = Mth.lerp(ahead, d.z - a.z, c.z - b.z);
                double aheadX = Mth.lerp(side, b.x - a.x, c.x - d.x), aheadZ = Mth.lerp(side, b.z - a.z, c.z - d.z);
                double offX = x - Mth.lerp2(side, ahead, a.x, d.x, b.x, c.x), offZ = z - Mth.lerp2(side, ahead, a.z, d.z, b.z, c.z);
                double area = sideX * aheadZ - sideZ * aheadX;
                side += (offX * aheadZ - offZ * aheadX) / area;
                ahead += (sideX * offZ - sideZ * offX) / area;
            }
            return new Vec2((float) side, (float) ahead);
        }

        @Override
        public float bed(double x, double z) {
            return 0.0F;
        }

        @Override
        public float sleeper(double x, double z) {
            return Float.NaN;
        }

        @Override
        public float full(double x, double z) {
            if (this.extra0 == 0.0F && this.extra1 == 0.0F) return THICKNESS;
            return THICKNESS + Mth.clampedLerp(this.extra0, this.extra1, this.place(x, z).x);
        }
    }

    /** as dark as a side of a block that looks where {@code normal} does */
    private void side(IRenderer renderer, Vec3 normal, float depthA, float depthB, Vec3 a, Vec3 b) {
        renderer.setNormal((float) normal.x, (float) normal.y, (float) normal.z);
        int shade = (int) (RoadbedSnowLayer.SHADE_X * normal.x * normal.x + RoadbedSnowLayer.SHADE_Z * normal.z * normal.z);
        this.layer.side(renderer, shade, depthA, depthB, (float) a.x, (float) a.y, (float) a.z, (float) b.x, (float) b.y, (float) b.z);
    }
}
