package tw.com.c_trec.rtmr.train.weather;

import jp.ngt.ngtlib.renderer.model.GroupObject;
import jp.ngt.ngtlib.renderer.model.IModelNGT;
import jp.ngt.rtm.entity.train.EntityTrainBase;
import jp.ngt.rtm.modelpack.cfg.TrainConfig;
import jp.ngt.rtm.modelpack.modelset.ModelSetVehicleBase;
import jp.ngt.rtm.render.ModelObject;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.Util;
import net.minecraft.util.Mth;
import tw.com.c_trec.rtmr.util.FaceHeight;

import java.util.Arrays;
import java.util.List;

/**
 * What keeps rain and snow out of a car: the highest face of its model over each cell of a grid, as the height map does for
 * blocks. So a closed car is dry below its roof and an open wagon only below its floor. Heights and places are those of the
 * car as {@link tw.com.c_trec.rtmr.train.standing.CarPose} has them. Read once per model, off the render thread.
 */
@Environment(EnvType.CLIENT)
public final class CarRoof {
    /** the size of a cell: as a cell is dry when any face reaches into it, so much too much is dry beside a wall */
    private static final double ACROSS = 0.0625D, ALONG = 0.125D;
    private static final double HALF_WIDTH = 2.0D;
    /** a face that reaches into a cell by less than this ends at the edge of the cell */
    private static final double TOUCHES = 1.0E-4D;
    private static final double HALF_ACROSS = ACROSS / 2.0D - TOUCHES, HALF_ALONG = ALONG / 2.0D - TOUCHES;
    /** bodies reach a little beyond the couplers; what is farther out are the beams of headlights */
    private static final double PAST_COUPLERS = 1.0D;
    /** how much more is dry around the car in {@link #wider} */
    private static final double MARGIN = 1.0D;
    private static final float NONE = Float.NEGATIVE_INFINITY;

    private record Grid(int columns, int rows, float[] heights) {
        static Grid empty(int columns, int rows) {
            float[] heights = new float[columns * rows];
            Arrays.fill(heights, NONE);
            return new Grid(columns, rows, heights);
        }

        double halfWidth() {
            return this.columns * ACROSS / 2.0D;
        }

        double halfLength() {
            return this.rows * ALONG / 2.0D;
        }

        int column(double x) {
            return Mth.floor((x + this.halfWidth()) / ACROSS);
        }

        int row(double z) {
            return Mth.floor((z + this.halfLength()) / ALONG);
        }

        void raise(int column, int row, float height) {
            int cell = row * this.columns + column;
            if (height > this.heights[cell]) this.heights[cell] = height;
        }

        /**
         * Counts in every cell it reaches into, with its highest point there: otherwise the last bit in front of a wall or a
         * window, and what is right under a steep face, would be wet. From above and from below, as a ceiling may be the only
         * roof a model has.
         */
        void addFace(float ax, float ay, float az, float bx, float by, float bz, float cx, float cy, float cz) {
            if (FaceHeight.isUpright(ax, az, bx, bz, cx, cz)) return;
            int firstColumn = Math.max(0, this.column(Math.min(ax, Math.min(bx, cx)))), lastColumn = Math.min(this.columns - 1, this.column(Math.max(ax, Math.max(bx, cx))));
            int firstRow = Math.max(0, this.row(Math.min(az, Math.min(bz, cz)))), lastRow = Math.min(this.rows - 1, this.row(Math.max(az, Math.max(bz, cz))));
            for (int row = firstRow; row <= lastRow; ++row) {
                double z = (row + 0.5D) * ALONG - this.halfLength();
                for (int column = firstColumn; column <= lastColumn; ++column) {
                    double x = (column + 0.5D) * ACROSS - this.halfWidth();
                    // the highest point is on an edge of the face or over a corner of the cell
                    double highest = Math.max(highestOfEdge(ax - x, ay, az - z, bx - x, by, bz - z), Math.max(highestOfEdge(bx - x, by, bz - z, cx - x, cy, cz - z), highestOfEdge(cx - x, cy, cz - z, ax - x, ay, az - z)));
                    for (int corner = 0; corner < 4; ++corner) {
                        float height = FaceHeight.at(ax, ay, az, bx, by, bz, cx, cy, cz, (float) (x + ((corner & 1) == 0 ? -HALF_ACROSS : HALF_ACROSS)), (float) (z + ((corner & 2) == 0 ? -HALF_ALONG : HALF_ALONG)));
                        // not for NaN either
                        if (height > highest) highest = height;
                    }
                    this.raise(column, row, (float) highest);
                }
            }
        }

        /** of the part of the line that is in a cell, seen from the middle of the cell; {@link #NONE} when it passes by */
        private static double highestOfEdge(double x0, double y0, double z0, double x1, double y1, double z1) {
            double from = Math.max(0.0D, Math.max(enters(x0, x1 - x0, HALF_ACROSS), enters(z0, z1 - z0, HALF_ALONG)));
            double to = Math.min(1.0D, Math.min(leaves(x0, x1 - x0, HALF_ACROSS), leaves(z0, z1 - z0, HALF_ALONG)));
            return from < to ? Math.max(y0 + from * (y1 - y0), y0 + to * (y1 - y0)) : NONE;
        }

        /** each cell as high as the highest one around it, on a grid that is larger by as much */
        Grid spread(int columnsAround, int rowsAround) {
            Grid spread = empty(this.columns + 2 * columnsAround, this.rows + 2 * rowsAround);
            for (int row = 0; row < spread.rows; ++row) {
                for (int column = 0; column < spread.columns; ++column) {
                    for (int r = Math.max(0, row - 2 * rowsAround); r <= Math.min(this.rows - 1, row); ++r) {
                        for (int c = Math.max(0, column - 2 * columnsAround); c <= Math.min(this.columns - 1, column); ++c) {
                            spread.raise(column, row, this.heights[r * this.columns + c]);
                        }
                    }
                }
            }
            return spread;
        }

        /** each cell as low as the lowest one next to it, on a grid that is smaller by one cell on every side */
        Grid shrunk() {
            Grid shrunk = empty(this.columns - 2, this.rows - 2);
            for (int row = 0; row < shrunk.rows; ++row) {
                for (int column = 0; column < shrunk.columns; ++column) {
                    float lowest = Float.POSITIVE_INFINITY;
                    for (int r = row; r <= row + 2; ++r) {
                        for (int c = column; c <= column + 2; ++c) lowest = Math.min(lowest, this.heights[r * this.columns + c]);
                    }
                    shrunk.raise(column, row, lowest);
                }
            }
            return shrunk;
        }
    }

    private final Grid grid;
    private final double top;
    private final CarRoof wider;

    private CarRoof(Grid grid, CarRoof wider) {
        this.grid = grid;
        this.wider = wider;
        float highest = NONE;
        for (float height : grid.heights) highest = Math.max(highest, height);
        this.top = highest;
    }

    // ---- made off the render thread, kept with the model ----

    /** the roof of the car, or null while it is not known: asked for here when nobody did */
    static CarRoof of(EntityTrainBase car) {
        ModelSetVehicleBase<TrainConfig> set = car.getResourceState().getResourceSet();
        // the model drawn while the one of the car is being built is no wagon without a roof
        if (set == null || set.isDummy() || set.modelObj == null) return null;
        ModelObject model = set.modelObj;
        if (model.carRoof == null && !model.carRoofRequested) {
            model.carRoofRequested = true;
            TrainConfig config = set.getConfig();
            Util.backgroundExecutor().execute(() -> model.carRoof = read(model.model, config));
        }
        return model.carRoof;
    }

    static CarRoof read(IModelNGT model, TrainConfig config) {
        float x = config.offset[0], y = config.offset[1], z = config.offset[2];
        Grid grid = Grid.empty((int) Math.ceil(2.0D * HALF_WIDTH / ACROSS), (int) Math.ceil(2.0D * (config.trainDistance + PAST_COUPLERS) / ALONG));
        List<GroupObject> groups = model.getGroupObjects();
        for (GroupObject group : groups) {
            group.forEachTriangle((ax, ay, az, bx, by, bz, cx, cy, cz) -> grid.addFace(ax + x, ay + y, az + z, bx + x, by + y, bz + z, cx + x, cy + y, cz + z));
        }
        if (groups.isEmpty()) addTop(grid, model.getSize(), x, y, z);
        // a slit between two parts of a roof is no opening
        Grid closed = grid.spread(1, 1).shrunk();
        return new CarRoof(closed, new CarRoof(closed.spread((int) (MARGIN / ACROSS), 0).spread(0, (int) (MARGIN / ALONG)), null));
    }

    /** models made of boxes or blocks tell only how large they are */
    private static void addTop(Grid grid, float[] size, float x, float y, float z) {
        float x0 = size[0] + x, z0 = size[2] + z, x1 = size[3] + x, top = size[4] + y, z1 = size[5] + z;
        grid.addFace(x0, top, z0, x1, top, z0, x1, top, z1);
        grid.addFace(x0, top, z0, x1, top, z1, x0, top, z1);
    }

    /** as if the car were larger by {@link #MARGIN} on every side */
    CarRoof wider() {
        return this.wider;
    }

    // ---- what is below it ----

    double halfWidth() {
        return this.grid.halfWidth();
    }

    double halfLength() {
        return this.grid.halfLength();
    }

    /** nothing is dry from here up */
    double top() {
        return this.top;
    }

    boolean isOver(double x, double y, double z) {
        int column = this.grid.column(x), row = this.grid.row(z);
        return column >= 0 && column < this.grid.columns && row >= 0 && row < this.grid.rows && y < this.height(column, row);
    }

    private float height(int column, int row) {
        return this.grid.heights[row * this.grid.columns + column];
    }

    /** where a line enters the space between -half and half, or 1 when it passes by */
    private static double enters(double start, double way, double half) {
        if (way == 0.0D) return Math.abs(start) < half ? 0.0D : 1.0D;
        return ((way > 0.0D ? -half : half) - start) / way;
    }

    private static double leaves(double start, double way, double half) {
        if (way == 0.0D) return 1.0D;
        return ((way > 0.0D ? half : -half) - start) / way;
    }

    /** adds the parts of the line from {@code x}, {@code y}, {@code z} that are below the roof; {@code dx}, {@code dy}, {@code dz} is the way to its end */
    void addDry(double x, double y, double z, double dx, double dy, double dz, DryStretches dry) {
        double at = Math.max(0.0D, Math.max(enters(x, dx, this.halfWidth()), enters(z, dz, this.halfLength())));
        double end = Math.min(1.0D, Math.min(leaves(x, dx, this.halfWidth()), leaves(z, dz, this.halfLength())));
        if (dy < 0.0D) at = Math.max(at, (this.top - y) / dy);
        else if (dy > 0.0D) end = Math.min(end, (this.top - y) / dy);
        else if (y >= this.top) return;
        if (!(at < end)) return;
        // from cell to cell
        int column = Mth.clamp(this.grid.column(x + at * dx), 0, this.grid.columns - 1), row = Mth.clamp(this.grid.row(z + at * dz), 0, this.grid.rows - 1);
        while (at < end) {
            double nextColumn = leavesCell(x + this.halfWidth(), dx, column, ACROSS), nextRow = leavesCell(z + this.halfLength(), dz, row, ALONG);
            double until = Math.min(end, Math.min(nextColumn, nextRow));
            if (until > at) {
                addBelow(this.height(column, row), y, dy, at, until, dry);
                at = until;
            }
            if (nextColumn <= nextRow) column += dx > 0.0D ? 1 : -1;
            else row += dz > 0.0D ? 1 : -1;
            if (column < 0 || column >= this.grid.columns || row < 0 || row >= this.grid.rows) return;
        }
    }

    private static double leavesCell(double start, double way, int cell, double size) {
        return way == 0.0D ? Double.POSITIVE_INFINITY : ((way > 0.0D ? cell + 1 : cell) * size - start) / way;
    }

    /** the part between {@code from} and {@code to} is in a cell of this height */
    private static void addBelow(float height, double y, double dy, double from, double to, DryStretches dry) {
        boolean startsBelow = y + from * dy < height, endsBelow = y + to * dy < height;
        if (startsBelow && endsBelow) dry.add(from, to);
        else if (startsBelow) dry.add(from, (height - y) / dy);
        else if (endsBelow) dry.add((height - y) / dy, to);
    }
}
