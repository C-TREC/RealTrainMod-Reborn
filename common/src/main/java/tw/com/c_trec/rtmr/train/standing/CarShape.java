package tw.com.c_trec.rtmr.train.standing;

import jp.ngt.rtm.entity.train.EntityTrainBase;
import jp.ngt.rtm.entity.util.ColFace;
import jp.ngt.rtm.entity.util.ColParts;
import jp.ngt.rtm.entity.util.CollisionObj;
import jp.ngt.rtm.modelpack.cfg.TrainConfig;
import jp.ngt.rtm.modelpack.modelset.ModelSetTrain;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.function.Function;

/**
 * The standing area of a car model, in its model space (see {@link CarPose}): the floor (model y = 0) over the
 * model's extent, plus the model's {@code collisionParts} faces as boxes (walls, seats, steps; the same boxes RTM's
 * CollisionHelper makes, ColFace#toBox, but in the car's own space, so they follow the car's slope and cant).
 * One per model set, shared by every car of that model.
 * <p>
 * Extent: the model geometry on a client ({@link #boundsProvider}); a dedicated server has no model geometry and uses
 * half the coupled distance (TrainConfig#trainDistance).
 */
public final class CarShape {
    /** client: the model geometry bounds [minX, minY, minZ, maxX, maxY, maxZ] of a model set, null when unknown */
    public static volatile Function<ModelSetTrain, float[]> boundsProvider = set -> null;

    /** trainDistance is half the coupled distance of two cars (EntityTrainBase#getDefaultDistanceToConnectedTrain), i.e. about half the car body: the floor reaches that far when the model is unknown */
    private static final float OVERHANG = 0.0F;
    private static final float CELL = 1.0F;

    private static final Map<ModelSetTrain, CarShape> CACHE = Collections.synchronizedMap(new WeakHashMap<>());

    public final float minX, maxX, minZ, maxZ;
    private final int faceCount;
    private final boolean fromModel;
    private final String[] partNames;
    private final AABB[] boxes;
    private final int[] boxPart;
    /** box indices per z cell (CELL long, from minZ - 1) */
    private final int[][] cells;
    private final float cellBase;

    private CarShape(float minX, float maxX, float minZ, float maxZ, boolean fromModel, @Nullable CollisionObj obj) {
        this.minX = minX;
        this.maxX = maxX;
        this.minZ = minZ;
        this.maxZ = maxZ;
        this.fromModel = fromModel;
        List<String> names = new ArrayList<>();
        List<AABB> list = new ArrayList<>();
        List<Integer> part = new ArrayList<>();
        int faces = 0;
        if (obj != null) {
            List<ColParts> parts = obj.getParts();
            for (int i = 0; i < parts.size(); ++i) {
                ColParts p = parts.get(i);
                names.add(p.name);
                for (int j = 0; j < p.faces.size(); ++j) {
                    ColFace face = p.faces.get(j);
                    ++faces;
                    if (face == null || face.vertices == null || face.vertices.length == 0 || face.normal == null) {
                        continue;
                    }
                    AABB box = face.toLocalBox();
                    if (box.getXsize() > 1.0E-4D && box.getYsize() > 1.0E-4D && box.getZsize() > 1.0E-4D) {
                        list.add(box);
                        part.add(names.size() - 1);
                    }
                }
            }
        }
        this.faceCount = faces;
        this.partNames = names.toArray(new String[0]);
        this.boxes = list.toArray(new AABB[0]);
        this.boxPart = new int[part.size()];
        for (int i = 0; i < this.boxPart.length; ++i) {
            this.boxPart[i] = part.get(i);
        }
        float lo = minZ - 1.0F, hi = maxZ + 1.0F;
        for (AABB b : this.boxes) {
            lo = Math.min(lo, (float) b.minZ);
            hi = Math.max(hi, (float) b.maxZ);
        }
        this.cellBase = lo;
        int n = Math.max(1, (int) Math.ceil((hi - lo) / CELL));
        List<List<Integer>> tmp = new ArrayList<>(n);
        for (int i = 0; i < n; ++i) {
            tmp.add(new ArrayList<>());
        }
        for (int i = 0; i < this.boxes.length; ++i) {
            int c0 = this.cell(this.boxes[i].minZ, n), c1 = this.cell(this.boxes[i].maxZ, n);
            for (int c = c0; c <= c1; ++c) {
                tmp.get(c).add(i);
            }
        }
        this.cells = new int[n][];
        for (int i = 0; i < n; ++i) {
            List<Integer> l = tmp.get(i);
            int[] a = new int[l.size()];
            for (int j = 0; j < a.length; ++j) {
                a[j] = l.get(j);
            }
            this.cells[i] = a;
        }
    }

    private int cell(double z, int n) {
        int c = (int) Math.floor((z - this.cellBase) / CELL);
        return c < 0 ? 0 : (c >= n ? n - 1 : c);
    }

    /** the shape of a car's model (cached per model set; rebuilt when faces arrive or the model becomes known) */
    @Nullable
    public static CarShape of(EntityTrainBase car) {
        ModelSetTrain set = car.getResourceState() == null ? null : car.getResourceState().getResourceSet();
        if (set == null || set.getConfig() == null) {
            return null;
        }
        CollisionObj obj = set.getCollisionObj();
        int faces = obj == null ? 0 : obj.faceCount();
        CarShape shape = CACHE.get(set);
        if (shape != null && shape.faceCount == faces && (shape.fromModel || boundsProvider.apply(set) == null)) {
            return shape;
        }
        float[] b = boundsProvider.apply(set);
        if (b != null && b[3] - b[0] > 0.5F && b[5] - b[2] > 0.5F) {
            float hw = Math.min(Math.max(Math.abs(b[0]), Math.abs(b[3])), 2.5F);
            shape = new CarShape(Math.max(b[0], -hw), Math.min(b[3], hw), b[2], b[5], true, obj);
        } else {
            TrainConfig cfg = set.getConfig();
            float hw = EntityTrainBase.TRAIN_WIDTH / 2.0F;
            float hl = Math.max(cfg.trainDistance, 1.0F) + OVERHANG;
            shape = new CarShape(-hw, hw, -hl, hl, false, obj);
        }
        CACHE.put(set, shape);
        return shape;
    }

    /** the names of the collisionParts parts */
    public String[] partNames() {
        return this.partNames.clone();
    }

    /** dev: the collisionParts boxes with their part names */
    public String describe() {
        StringBuilder sb = new StringBuilder("x " + this.minX + ".." + this.maxX + " z " + this.minZ + ".." + this.maxZ + (this.fromModel ? " (model)" : " (estimate)") + ", " + this.boxes.length + " boxes");
        for (int i = 0; i < this.boxes.length; ++i) {
            AABB b = this.boxes[i];
            sb.append(String.format("%n  %s [%.2f %.2f %.2f .. %.2f %.2f %.2f]", this.partNames[this.boxPart[i]], b.minX, b.minY, b.minZ, b.maxX, b.maxY, b.maxZ));
        }
        return sb.toString();
    }

    public boolean inside(double x, double z, float margin, float front, float back) {
        return x >= this.minX - margin && x <= this.maxX + margin && z >= this.minZ - back - margin && z <= this.maxZ + front + margin;
    }

    /**
     * The collision shapes near a local box: the floor slab (top at y = 0, from the back to the front end, extended
     * over the gangway to a coupled car: front / back) and the collisionParts boxes of the parts not excluded by the
     * car's state (pack scripts exclude e.g. open doors).
     */
    public void collect(AABB query, List<String> exclusion, float front, float back, List<VoxelShape> out) {
        AABB floor = new AABB(this.minX, -1.0D, this.minZ - back, this.maxX, 0.0D, this.maxZ + front);
        if (floor.intersects(query)) {
            out.add(Shapes.create(floor));
        }
        if (this.boxes.length == 0) {
            return;
        }
        int n = this.cells.length;
        int c0 = this.cell(query.minZ, n), c1 = this.cell(query.maxZ, n);
        int[] seen = c0 == c1 ? null : new int[this.boxes.length];
        for (int c = c0; c <= c1; ++c) {
            for (int i : this.cells[c]) {
                if (seen != null) {
                    if (seen[i] != 0) {
                        continue;
                    }
                    seen[i] = 1;
                }
                AABB b = this.boxes[i];
                if (b.intersects(query) && (exclusion.isEmpty() || !exclusion.contains(this.partNames[this.boxPart[i]]))) {
                    out.add(Shapes.create(b));
                }
            }
        }
    }

    /** the top of the highest shape under a point within the step height (local), or NaN */
    public double groundBelow(double x, double y, double z, double halfWidth, List<String> exclusion, float front, float back) {
        AABB q = new AABB(x - halfWidth, y - 1.0D, z - halfWidth, x + halfWidth, y + 0.6D, z + halfWidth);
        List<VoxelShape> shapes = new ArrayList<>();
        this.collect(q, exclusion, front, back, shapes);
        double top = Double.NaN;
        for (VoxelShape s : shapes) {
            double t = s.max(net.minecraft.core.Direction.Axis.Y);
            if (t <= y + 0.6D && (Double.isNaN(top) || t > top)) {
                top = t;
            }
        }
        return top;
    }
}
