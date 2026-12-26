package tw.com.c_trec.rtmr.rail;

import it.unimi.dsi.fastutil.longs.Long2IntMap;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2LongOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongIterator;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import jp.ngt.ngtlib.renderer.IRenderer;
import jp.ngt.rtm.rail.BlockLargeRailBase;
import jp.ngt.rtm.rail.RenderRailBlock;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.Arrays;

/**
 * The patches of thinning snow of one rail ({@link SnowPattern}), laid on whatever ground a kind of roadbed has. Cells
 * beside each other that lie in one plane are one face.
 */
@Environment(EnvType.CLIENT)
final class SnowPatches {
    /** what the patches lie on; heights are above a plane that follows the rail */
    interface Ground {
        /** the height of the plane in the world */
        double plane(double x, double z);

        /** the height of the ground, NaN where there is none */
        float bed(double x, double z);

        /** the height of the full snow */
        float full(double x, double z);

        /** the plane above the bottom of the rail block */
        float bottom();

        /** how far below the full snow a sleeper there ends; NaN where there is none, or where full snow leaves them bare */
        float sleeper(double x, double z);
    }

    private static final int CELLS = SnowPattern.CELLS;
    /** the top of the sleepers of most models and the foot of their rails; a patch less than the other away from it flickers */
    private static final float SLEEPERS = 0.125F;
    private static final float CLEAR = 0.0065F;
    /** snow thinner than this does not lie visibly */
    private static final float THINNEST = 0.005F;
    /** the sides of patches this thick show, lower ones would only outline the patch */
    private static final float SIDE_FROM = 0.025F;
    private static final float LEVEL = 0.0005F;
    /**
     * faces go this far beyond their cells: where faces of other sizes meet, single pixels between them would stay open, and
     * sides in the plane of the sides of a sleeper or a rail, which often are at or near the edge of a cell, would flicker
     */
    private static final double OVERLAP = 0.006D;
    /**
     * a cell is over a sleeper when a place this far inside its edges is: they are often just on that of a sleeper. Less than
     * {@link #OVERLAP}, so the snow of the cell beside it covers what is not found
     */
    private static final double SLEEPER_INSET = 0.004D;
    /** places looked at along each side of a cell */
    private static final int SLEEPER_SAMPLES = 3;
    /** a cut off corner smaller than this is not drawn */
    private static final double SMALLEST = 1.0E-5D;
    /** how far a block of the roadbed can be from the place on it that a place beside it counts as, in blocks */
    static final int REACH = 3;

    private final ClientLevel level;
    private final RoadbedSnowLayer layer;
    private final SnowFade fade;
    private final int distance;
    /** the blocks of the fade by column */
    private final Long2LongOpenHashMap blocks = new Long2LongOpenHashMap();
    /** the columns of its sources */
    private final LongOpenHashSet sources = new LongOpenHashSet();
    private final Long2ObjectOpenHashMap<SnowPattern> patterns = new Long2ObjectOpenHashMap<>();
    /** of the columns beside the roadbed, where {@link #patterns} has none */
    private final Long2ObjectOpenHashMap<SnowPattern> patternsBeside = new Long2ObjectOpenHashMap<>();
    /** of the columns of the roadbed, for the snow beside them */
    private final Long2ObjectOpenHashMap<SnowPattern.Places> places = new Long2ObjectOpenHashMap<>();
    /** at the corners of blocks */
    private final Long2IntOpenHashMap lights = new Long2IntOpenHashMap();
    /** of the block being drawn */
    private int y;
    /** the heights at the corners of each cell of the block being drawn (x0 z0, x1 z0, x0 z1, x1 z1), NaN where there is no snow */
    private final float[] heights = new float[CELLS * CELLS * 4];
    private final boolean[] drawn = new boolean[CELLS * CELLS];
    /** how far the faces being drawn go beyond their cells, {@link #OVERLAP} or more */
    private double overlap = OVERLAP;

    SnowPatches(ClientLevel level, RoadbedSnowLayer layer, SnowFade fade, int distance) {
        this.level = level;
        this.layer = layer;
        this.fade = fade;
        this.distance = distance;
        for (LongIterator it = fade.blocks().iterator(); it.hasNext(); ) {
            long block = it.nextLong();
            this.blocks.put(ChunkPos.asLong(BlockPos.getX(block), BlockPos.getZ(block)), block);
        }
        for (LongIterator it = fade.sources().iterator(); it.hasNext(); ) {
            long source = it.nextLong();
            this.sources.add(ChunkPos.asLong(BlockPos.getX(source), BlockPos.getZ(source)));
        }
    }

    /** the block of the fade in this column, or null */
    BlockPos block(long column) {
        return this.blocks.containsKey(column) ? BlockPos.of(this.blocks.get(column)) : null;
    }

    // ---- the pattern of a column ----

    private SnowPattern pattern(int x, int z) {
        long column = ChunkPos.asLong(x, z);
        return this.patterns.computeIfAbsent(column, key -> {
            BlockPos block = this.block(column);
            if (block == null) return null;
            boolean open = this.fade.partly().containsKey(block.asLong());
            int corners = this.fade.partly().get(block.asLong());
            SnowPattern.Open whiteness = (dx, dz) -> open ? SnowCover.whiteness(corners, dx, dz) : Double.NaN;
            return new SnowPattern(x, z, this.distance, new SnowPattern.Near(x, z, this.near(block.asLong(), !open), this.distance, whiteness));
        });
    }

    /** beside the roadbed snow is as far away as at the edge of the roadbed, near its block {@code beside} */
    private SnowPattern pattern(int x, int z, BlockPos beside, LongOpenHashSet roadbed) {
        if (this.blocks.containsKey(ChunkPos.asLong(x, z))) return this.pattern(x, z);
        return this.patternsBeside.computeIfAbsent(ChunkPos.asLong(x, z), key -> {
            LongArrayList near = nearestTo(roadbed, x, z, beside);
            return new SnowPattern(x, z, this.distance, this.goesOnAt(x, z, beside) ? this.placesOfNextRail(x, z, beside, near) : (dx, dz) -> {
                EdgePlace edge = edgePlace(near, x, z, dx, dz);
                return this.placesOf(edge.column, beside.getY()).at(edge.x, edge.z);
            });
        });
    }

    /** the roadbed of another rail is the next block */
    private boolean goesOnAt(int x, int z, BlockPos beside) {
        if (Math.abs(beside.getX() - x) > 1 || Math.abs(beside.getZ() - z) > 1) return false;
        for (int dy = -1; dy <= 1; ++dy) {
            if (this.level.getBlockState(new BlockPos(x, beside.getY() + dy, z)).getBlock() instanceof BlockLargeRailBase) return true;
        }
        return false;
    }

    /** as far away as they are, and as white as the edge of this roadbed */
    private SnowPattern.Places placesOfNextRail(int x, int z, BlockPos beside, LongArrayList near) {
        return new SnowPattern.Near(x, z, this.near(BlockPos.asLong(x, beside.getY(), z), true), this.distance, (dx, dz) -> {
            EdgePlace edge = edgePlace(near, x, z, dx, dz);
            return this.openness(edge.column, edge.x, edge.z);
        });
    }

    private SnowPattern.Places placesOf(long column, int y) {
        return this.places.computeIfAbsent(column, key -> {
            int x = ChunkPos.getX(column), z = ChunkPos.getZ(column);
            BlockPos block = this.block(column);
            long at = block == null ? BlockPos.asLong(x, y, z) : block.asLong();
            return new SnowPattern.Near(x, z, this.near(at, true), this.distance, (dx, dz) -> this.openness(column, dx, dz));
        });
    }

    /** of the columns those that can be the nearest one of a place in the column x, z; it is not far from {@code beside} */
    private static LongArrayList nearestTo(LongOpenHashSet columns, int x, int z, BlockPos beside) {
        LongArrayList near = new LongArrayList();
        double nearest = Double.MAX_VALUE;
        for (int dz = -REACH; dz <= REACH; ++dz) {
            for (int dx = -REACH; dx <= REACH; ++dx) {
                long column = ChunkPos.asLong(beside.getX() + dx, beside.getZ() + dz);
                if (!columns.contains(column)) continue;
                near.add(column);
                nearest = Math.min(nearest, distance(column, x, z));
            }
        }
        // half a diagonal from the middle to the place and to the edge of the column, for both
        double farthest = nearest + 2.0D * Mth.SQRT_OF_TWO;
        near.removeIf((long column) -> distance(column, x, z) > farthest);
        return near;
    }

    private static double distance(long column, int x, int z) {
        return Math.sqrt(Mth.lengthSquared(ChunkPos.getX(column) - x, ChunkPos.getZ(column) - z));
    }

    /** at a place in the column of the roadbed; one that is neither in the fade nor a source of it is bare */
    private double openness(long column, float x, float z) {
        BlockPos block = this.block(column);
        if (block == null) return this.sources.contains(column) ? Double.NaN : 0.0D;
        return this.fade.partly().containsKey(block.asLong()) ? SnowCover.whiteness(this.fade.partly().get(block.asLong()), x, z) : Double.NaN;
    }

    /** what of the fade can count at a place in the block; partly white sources do for sheltered places only */
    private SnowFade near(long block, boolean sheltered) {
        SnowFade near = new SnowFade(this.fade.blocks(), this.sourcesNear(block), new Long2IntOpenHashMap(), new LongOpenHashSet(), this.fade.walls());
        for (Long2IntMap.Entry entry : (sheltered ? this.fade.partly() : near.partly()).long2IntEntrySet()) {
            if (this.reaches(entry.getLongKey(), block)) near.partly().put(entry.getLongKey(), entry.getIntValue());
        }
        for (LongIterator it = this.fade.bare().iterator(); it.hasNext(); ) {
            long bare = it.nextLong();
            if (SnowFade.reaches(bare, block, this.distance)) near.bare().add(bare);
        }
        return near;
    }

    private boolean reaches(long source, long block) {
        return SnowFade.reaches(source, block, this.distance) && SnowFade.isOpen(source, block, this.fade.walls()::contains);
    }

    /** the sources that can be the nearest one of a place in the block */
    private LongOpenHashSet sourcesNear(long block) {
        LongOpenHashSet near = new LongOpenHashSet();
        double x = BlockPos.getX(block) + 0.5D, z = BlockPos.getZ(block) + 0.5D, nearest = Double.MAX_VALUE;
        for (LongIterator it = this.fade.sources().iterator(); it.hasNext(); ) {
            long source = it.nextLong();
            if (!this.reaches(source, block)) continue;
            near.add(source);
            nearest = Math.min(nearest, Math.sqrt(SnowFade.squaredDistance(source, x, z)));
        }
        // half the diagonal of a block, once from the middle to the place and once back
        double farthest = nearest + Mth.SQRT_OF_TWO;
        near.removeIf((long source) -> SnowFade.squaredDistance(source, x, z) > farthest * farthest);
        return near;
    }

    /** a place on the edge of the roadbed, beside the corner of its column */
    private record EdgePlace(long column, float x, float z) {
    }

    /** the place of the columns nearest to x + dx, z + dz */
    private static EdgePlace edgePlace(LongArrayList columns, int x, int z, float dx, float dz) {
        float nearest = Float.MAX_VALUE, edgeX = 0.0F, edgeZ = 0.0F;
        long nearestColumn = columns.getLong(0);
        for (int i = 0; i < columns.size(); ++i) {
            long column = columns.getLong(i);
            float inX = x + dx - ChunkPos.getX(column), inZ = z + dz - ChunkPos.getZ(column), onX = Mth.clamp(inX, 0.0F, 1.0F), onZ = Mth.clamp(inZ, 0.0F, 1.0F);
            float distance = Mth.square(inX - onX) + Mth.square(inZ - onZ);
            if (distance >= nearest) continue;
            nearest = distance;
            nearestColumn = column;
            edgeX = onX;
            edgeZ = onZ;
        }
        return new EdgePlace(nearestColumn, edgeX, edgeZ);
    }

    // ---- drawing ----

    /** the patches of one block of the roadbed; the normal is set */
    void draw(IRenderer renderer, int x, int z, Ground ground) {
        SnowPattern pattern = this.pattern(x, z);
        this.y = BlockPos.getY(this.blocks.get(ChunkPos.asLong(x, z)));
        if (pattern.isEmpty() || !this.measure(pattern, x, z, ground, null)) return;
        this.drawTops(renderer, x, z, ground, null);
        this.drawSides(renderer, x, z, ground, (i, j) -> this.isWhite(x, z, i, j));
        if (!this.measureSleepers(pattern, x, z, ground)) return;
        // where the ground is not level the sleepers lean, and their tops are that much beside their places on the plan
        double leaning = Math.hypot(ground.plane(x + 1, z) - ground.plane(x, z), ground.plane(x, z + 1) - ground.plane(x, z));
        this.overlap = OVERLAP + SLEEPERS * leaning;
        RenderRailBlock.topNormal(renderer, (float) ground.plane(x, z + 1), (float) ground.plane(x + 1, z + 1), (float) ground.plane(x + 1, z), (float) ground.plane(x, z));
        this.drawTops(renderer, x, z, ground, null);
        this.drawSides(renderer, x, z, ground, (i, j) -> this.isOverSleeper(x, z, i, j, ground));
        this.overlap = OVERLAP;
    }

    /**
     * the patches inside an outline, four corners in the order x0 z1, x1 z1, x1 z0, x0 z0 of a strip that goes ahead
     * along z; {@code beside} is the block of {@code roadbed} (its columns) that decides about it, {@code besideOnly}: the
     * roadbed itself has patches of its own
     */
    void draw(IRenderer renderer, Vec3[] outline, Ground ground, BlockPos beside, LongOpenHashSet roadbed, boolean besideOnly) {
        this.y = beside.getY();
        double minX = Double.MAX_VALUE, minZ = Double.MAX_VALUE, maxX = -Double.MAX_VALUE, maxZ = -Double.MAX_VALUE;
        for (Vec3 corner : outline) {
            minX = Math.min(minX, corner.x);
            minZ = Math.min(minZ, corner.z);
            maxX = Math.max(maxX, corner.x);
            maxZ = Math.max(maxZ, corner.z);
        }
        for (int x = Mth.floor(minX); x < maxX; ++x) {
            for (int z = Mth.floor(minZ); z < maxZ; ++z) {
                if (besideOnly && roadbed.contains(ChunkPos.asLong(x, z))) continue;
                SnowPattern pattern = this.pattern(x, z, beside, roadbed);
                if (!pattern.isEmpty() && this.measure(pattern, x, z, ground, new AABB(minX, 0.0D, minZ, maxX, 0.0D, maxZ))) this.drawTops(renderer, x, z, ground, outline);
            }
        }
    }

    /** fills {@link #heights} for the cells within the bounds (all when null); false when there is no snow */
    private boolean measure(SnowPattern pattern, int x, int z, Ground ground, AABB bounds) {
        boolean any = false;
        for (int j = 0; j < CELLS; ++j) {
            for (int i = 0; i < CELLS; ++i) {
                byte kind = pattern.kind(i, j);
                int cell = i + j * CELLS;
                boolean bare = kind == SnowPattern.BARE || bounds != null && !bounds.intersects(x + (double) i / CELLS, -1.0D, z + (double) j / CELLS,
                        x + (i + 1.0D) / CELLS, 1.0D, z + (j + 1.0D) / CELLS);
                for (int corner = 0; corner < 4 && !bare; ++corner) {
                    int ci = i + (corner & 1), cj = j + (corner >> 1);
                    this.heights[cell * 4 + corner] = height(pattern, kind, ci, cj, ground, x + (double) ci / CELLS, z + (double) cj / CELLS);
                    bare = Float.isNaN(this.heights[cell * 4 + corner]);
                }
                if (bare) Arrays.fill(this.heights, cell * 4, cell * 4 + 4, Float.NaN);
                this.drawn[cell] = bare;
                any |= !bare;
            }
        }
        return any;
    }

    /** the highest in the cell that begins at x, z, so that no strip of a sleeper is left bare */
    private static float sleeper(Ground ground, double x, double z) {
        double step = (1.0D / CELLS - 2.0D * SLEEPER_INSET) / (SLEEPER_SAMPLES - 1);
        float least = Float.NaN;
        for (int i = 0; i < SLEEPER_SAMPLES * SLEEPER_SAMPLES; ++i) {
            float below = ground.sleeper(x + SLEEPER_INSET + i % SLEEPER_SAMPLES * step, z + SLEEPER_INSET + i / SLEEPER_SAMPLES * step);
            if (Float.isNaN(least) || below < least) least = below;
        }
        return least;
    }

    /** the same for the snow on the sleepers, on the white cells over one */
    private boolean measureSleepers(SnowPattern pattern, int x, int z, Ground ground) {
        boolean any = false;
        for (int j = 0; j < CELLS; ++j) {
            for (int i = 0; i < CELLS; ++i) {
                int cell = i + j * CELLS;
                float below = pattern.kind(i, j) == SnowPattern.BARE ? Float.NaN : sleeper(ground, x + (double) i / CELLS, z + (double) j / CELLS);
                this.drawn[cell] = Float.isNaN(below);
                if (this.drawn[cell]) {
                    Arrays.fill(this.heights, cell * 4, cell * 4 + 4, Float.NaN);
                    continue;
                }
                any = true;
                for (int corner = 0; corner < 4; ++corner) {
                    this.heights[cell * 4 + corner] = ground.full(x + (double) (i + (corner & 1)) / CELLS, z + (double) (j + (corner >> 1)) / CELLS) - Math.max(0.0F, below - CLEAR);
                }
            }
        }
        return any;
    }

    private static float height(SnowPattern pattern, byte kind, int i, int j, Ground ground, double x, double z) {
        float bed = ground.bed(x, z), full = ground.full(x, z);
        if (!(full - bed >= THINNEST)) return Float.NaN;
        float level = bed + Math.min(full - bed, SnowPattern.LEVELS[Math.max(0, kind - 1)]);
        float fromSleepers = level + ground.bottom() - SLEEPERS;
        if (Math.abs(fromSleepers) < CLEAR) {
            float below = level - fromSleepers - CLEAR;
            level = below - bed >= THINNEST ? below : level - fromSleepers + CLEAR;
        }
        return kind == SnowPattern.RAMP ? Mth.lerp(pattern.ramp(i, j), full, level) : level;
    }

    private boolean isFlat(int a, int b) {
        return Math.abs(this.heights[a] - this.heights[b]) < LEVEL;
    }

    /** the cell goes on from the one before it: level in that direction and as high on both sides */
    private boolean goesOn(int cell, int next, int across) {
        int along = 3 - across;
        return !this.drawn[next] && this.isFlat(cell * 4, next * 4) && this.isFlat(cell * 4 + across, next * 4 + across)
                && this.isFlat(next * 4, next * 4 + along) && this.isFlat(next * 4 + across, next * 4 + 3);
    }

    private void drawTops(IRenderer renderer, int x, int z, Ground ground, Vec3[] outline) {
        for (int j = 0; j < CELLS; ++j) {
            for (int i = 0; i < CELLS; ++i) {
                int cell = i + j * CELLS, i1 = i, j1 = j;
                if (this.drawn[cell]) continue;
                boolean levelX = this.isFlat(cell * 4, cell * 4 + 1) && this.isFlat(cell * 4 + 2, cell * 4 + 3);
                boolean levelZ = this.isFlat(cell * 4, cell * 4 + 2) && this.isFlat(cell * 4 + 1, cell * 4 + 3);
                while (levelX && i1 + 1 < CELLS && this.goesOn(cell, i1 + 1 + j * CELLS, 2)) ++i1;
                while (levelZ && j1 + 1 < CELLS && this.rowGoesOn(cell, i, i1, j1 + 1)) ++j1;
                for (int row = j; row <= j1; ++row) Arrays.fill(this.drawn, i + row * CELLS, i1 + 1 + row * CELLS, true);
                this.drawTop(renderer, x, z, i, j, i1, j1, ground, outline);
            }
        }
    }

    private boolean rowGoesOn(int cell, int i0, int i1, int row) {
        for (int i = i0; i <= i1; ++i) {
            if (!this.goesOn(cell, i + row * CELLS, 1)) return false;
        }
        return true;
    }

    private void drawTop(IRenderer renderer, int x, int z, int i0, int j0, int i1, int j1, Ground ground, Vec3[] outline) {
        double x0 = this.edge(x, i0, 0), x1 = this.edge(x, i1, 1), z0 = this.edge(z, j0, 0), z1 = this.edge(z, j1, 1);
        float h00 = this.heights[(i0 + j0 * CELLS) * 4], h10 = this.heights[(i1 + j0 * CELLS) * 4 + 1];
        float h01 = this.heights[(i0 + j1 * CELLS) * 4 + 2], h11 = this.heights[(i1 + j1 * CELLS) * 4 + 3];
        Vec3[] face = {new Vec3(x0, h01, z1), new Vec3(x1, h11, z1), new Vec3(x1, h10, z0), new Vec3(x0, h00, z0)};
        if (outline != null) face = cut(face, outline);
        // a face of more corners as a fan of quads, the last one a triangle when a corner is missing
        for (int i = 1; i + 1 < face.length; i += 2) {
            this.vertex(renderer, face[0], x, z, ground);
            this.vertex(renderer, face[i], x, z, ground);
            this.vertex(renderer, face[i + 1], x, z, ground);
            this.vertex(renderer, face[Math.min(i + 2, face.length - 1)], x, z, ground);
        }
    }

    /** where the faces of a cell end at its lower (0) or upper (1) end */
    private double edge(int block, int cell, int end) {
        return block + (double) (cell + end) / CELLS + (end == 0 ? -this.overlap : this.overlap);
    }

    private void vertex(IRenderer renderer, Vec3 at, int x, int z, Ground ground) {
        renderer.setBrightness(this.light(x, z, at.x - x, at.z - z));
        renderer.addVertexWithUV((float) at.x, (float) (ground.plane(at.x, at.z) + at.y), (float) at.z, this.layer.u((float) (at.x - x)), this.layer.v((float) (at.z - z)));
    }

    /** between the corners of the block, so that the light under a roof falls off evenly and without an edge where the full snow ends */
    private int light(int x, int z, double partX, double partZ) {
        int a = this.cornerLight(x, z), b = this.cornerLight(x + 1, z), c = this.cornerLight(x, z + 1), d = this.cornerLight(x + 1, z + 1);
        double sky = Mth.lerp2(partX, partZ, LightTexture.sky(a), LightTexture.sky(b), LightTexture.sky(c), LightTexture.sky(d));
        double block = Mth.lerp2(partX, partZ, LightTexture.block(a), LightTexture.block(b), LightTexture.block(c), LightTexture.block(d));
        // the shader takes whole levels of block light only
        return this.layer.terrainLight(LightTexture.pack((int) Math.round(block), 0) | (int) Math.round(sky * 16.0D) << 16);
    }

    /** the brightest of the four blocks around, which at the border is the light of the full snow */
    private int cornerLight(int x, int z) {
        return this.lights.computeIfAbsent(BlockPos.asLong(x, this.y, z), corner -> {
            int block = 0, sky = 0;
            for (int i = 0; i < 4; ++i) {
                int light = LevelRenderer.getLightColor(this.level, new BlockPos(x - (i & 1), this.y, z - (i >> 1)));
                block = Math.max(block, LightTexture.block(light));
                sky = Math.max(sky, LightTexture.sky(light));
            }
            return LightTexture.pack(block, sky);
        });
    }

    /** what of the face is inside the outline, both convex and in the same order of corners */
    private static Vec3[] cut(Vec3[] face, Vec3[] outline) {
        for (int i = 0; i < outline.length && face.length > 0; ++i) {
            Vec3 from = outline[i], to = outline[(i + 1) % outline.length];
            Vec3[] kept = new Vec3[face.length + 1];
            int n = 0;
            for (int k = 0; k < face.length; ++k) {
                Vec3 a = face[k], b = face[(k + 1) % face.length];
                double insideA = inside(from, to, a), insideB = inside(from, to, b);
                if (insideA >= 0.0D) kept[n++] = a;
                if (insideA > 0.0D && insideB < 0.0D || insideA < 0.0D && insideB > 0.0D) kept[n++] = a.lerp(b, insideA / (insideA - insideB));
            }
            face = Arrays.copyOf(kept, n);
        }
        return area(face) < SMALLEST ? new Vec3[0] : face;
    }

    /** positive to the inner side of the edge */
    private static double inside(Vec3 from, Vec3 to, Vec3 at) {
        return (to.z - from.z) * (at.x - from.x) - (to.x - from.x) * (at.z - from.z);
    }

    private static double area(Vec3[] face) {
        double area = 0.0D;
        for (int i = 1; i + 1 < face.length; ++i) area += inside(face[0], face[i], face[i + 1]) / 2.0D;
        return area;
    }

    // ---- the sides ----

    /** the cells (also one beyond the block) beside which a cell needs no side */
    private interface Hidden {
        boolean at(int i, int j);
    }

    private void drawSides(IRenderer renderer, int x, int z, Ground ground, Hidden hidden) {
        renderer.setNormal(0.0F, 0.0F, 1.0F);
        this.drawSides(renderer, x, z, 0, 1, 2, 3, RoadbedSnowLayer.SHADE_Z, ground, hidden);
        renderer.setNormal(1.0F, 0.0F, 0.0F);
        this.drawSides(renderer, x, z, 1, 0, 3, 1, RoadbedSnowLayer.SHADE_X, ground, hidden);
        renderer.setNormal(0.0F, 0.0F, -1.0F);
        this.drawSides(renderer, x, z, 0, -1, 1, 0, RoadbedSnowLayer.SHADE_Z, ground, hidden);
        renderer.setNormal(-1.0F, 0.0F, 0.0F);
        this.drawSides(renderer, x, z, -1, 0, 0, 2, RoadbedSnowLayer.SHADE_X, ground, hidden);
    }

    /** of all cells towards dx, dz; corners a and b from left to right as seen from there */
    private void drawSides(IRenderer renderer, int x, int z, int dx, int dz, int a, int b, int shade, Ground ground, Hidden hidden) {
        for (int j = 0; j < CELLS; ++j) {
            for (int i = 0; i < CELLS; ++i) {
                int cell = (i + j * CELLS) * 4;
                float heightA = this.heights[cell + a], heightB = this.heights[cell + b];
                if (Float.isNaN(heightA + heightB) || hidden.at(i + dx, j + dz)) continue;
                double ax = this.edge(x, i, a & 1), az = this.edge(z, j, a >> 1), bx = this.edge(x, i, b & 1), bz = this.edge(z, j, b >> 1);
                float depthA = heightA - ground.bed(ax, az), depthB = heightB - ground.bed(bx, bz);
                if (!(Math.max(depthA, depthB) >= SIDE_FROM)) continue;
                renderer.setBrightness(this.light(x, z, ax - x, az - z));
                this.layer.side(renderer, shade, depthA, depthB, (float) ax, (float) (ground.plane(ax, az) + heightA), (float) az,
                        (float) bx, (float) (ground.plane(bx, bz) + heightB), (float) bz);
            }
        }
    }

    /** the snow on the sleeper goes on in the cell */
    private boolean isOverSleeper(int x, int z, int i, int j, Ground ground) {
        if (isInBlock(i, j)) return !Float.isNaN(this.heights[(i + j * CELLS) * 4]);
        return this.isPatch(x, z, i, j) && !Float.isNaN(sleeper(ground, x + (double) i / CELLS, z + (double) j / CELLS));
    }

    private static boolean isInBlock(int i, int j) {
        return i >= 0 && i < CELLS && j >= 0 && j < CELLS;
    }

    /** the cell is white in the pattern of this rail; that of another rail does not count, which can go */
    private boolean isPatch(int x, int z, int i, int j) {
        SnowPattern pattern = this.pattern(x + Math.floorDiv(i, CELLS), z + Math.floorDiv(j, CELLS));
        return pattern != null && pattern.kind(Math.floorMod(i, CELLS), Math.floorMod(j, CELLS)) != SnowPattern.BARE;
    }

    /** the cell has snow as high as beside it */
    private boolean isWhite(int x, int z, int i, int j) {
        if (isInBlock(i, j)) return !Float.isNaN(this.heights[(i + j * CELLS) * 4]);
        return this.isPatch(x, z, i, j);
    }
}
