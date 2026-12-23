package tw.com.c_trec.rtmr.formation;

import jp.ngt.ngtlib.io.NGTLog;
import jp.ngt.ngtlib.math.NGTMath;
import jp.ngt.ngtlib.util.PermissionManager;
import jp.ngt.rtm.RTMConfig;
import jp.ngt.rtm.RTMCore;
import jp.ngt.rtm.entity.train.EntityBogie;
import jp.ngt.rtm.entity.train.EntityFreightCar;
import jp.ngt.rtm.entity.train.EntityTanker;
import jp.ngt.rtm.entity.train.EntityTrainBase;
import jp.ngt.rtm.entity.train.EntityTrainDieselCar;
import jp.ngt.rtm.entity.train.EntityTrainElectricCar;
import jp.ngt.rtm.entity.train.EntityTrainTest;
import jp.ngt.rtm.entity.train.parts.EntityVehiclePart;
import jp.ngt.rtm.entity.train.util.TrainState;
import jp.ngt.rtm.item.ItemTrain;
import jp.ngt.rtm.modelpack.cfg.TrainConfig;
import jp.ngt.rtm.rail.TileEntityLargeRailBase;
import jp.ngt.rtm.rail.TileEntityLargeRailCore;
import jp.ngt.rtm.rail.util.RailMap;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;

import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Formation tool, server side: places a whole formation on the rail a player clicked. Car 1
 * stands at the clicked place facing where the player looks, the other cars follow behind it along the rail (curves,
 * slopes, switches as they are set). The bogies are placed the way a moving formation keeps them
 * (BogieController#moveTrainWithBogie: the two bogies of a car their distance apart, the facing bogies of two cars the
 * coupling distance less their offsets apart), the body between its bogies (BogieController#updateTrainPos). Nothing is
 * placed when the rail is too short or a vehicle stands in the way. The cars are coupled at once the way RTM couples
 * two touching cars (Formation#connectTrain), then car 1 is the control car and the brake is the emergency brake.
 */
public final class FormationPlacer {
    /** walking step along the rail (blocks) */
    private static final double STEP = 0.25D;

    private FormationPlacer() {
    }

    /** who may place with the tool: RTM's vehicle permission, and creative mode or an operator */
    public static boolean mayPlace(Player player, boolean tell) {
        boolean permitted = tell ? PermissionManager.INSTANCE.hasPermission(player, RTMCore.EDIT_VEHICLE)
                : PermissionManager.INSTANCE.hasPermissionInternal(player, RTMCore.EDIT_VEHICLE);
        if (!permitted) return false;
        if (player.isCreative() || player.hasPermissions(2)) return true;
        if (tell) NGTLog.sendChatMessage(player, "rtmr.formation.creative_only");
        return false;
    }

    /** the bogie of a car on its car-1 side: the one ahead of the body (larger z), the other one when the car is reversed */
    public static int frontBogieId(TrainConfig cfg, boolean reversed) {
        float[][] bp = cfg.getBogiePos();
        int larger = bp[0][2] >= bp[1][2] ? 0 : 1;
        return reversed ? 1 - larger : larger;
    }

    /** one car's bogie layout along the formation (front = the car 1 side) */
    private static final class CarGeo {
        final TrainConfig cfg;
        final boolean reversed;
        final int frontId, backId;
        final double frontOff, backOff, span, half;

        CarGeo(TrainConfig cfg, boolean reversed) {
            this.cfg = cfg;
            this.reversed = reversed;
            float[][] bp = cfg.getBogiePos();
            this.frontId = frontBogieId(cfg, reversed);
            this.backId = 1 - this.frontId;
            this.frontOff = Math.abs(bp[this.frontId][2]);
            this.backOff = Math.abs(bp[this.backId][2]);
            this.span = Math.abs(bp[0][2] - bp[1][2]);
            this.half = cfg.trainDistance;
        }
    }

    /** walks along the rails with an unspawned bogie (EntityBogie#moveAlongRail: rail ends, switches as set) */
    private static final class Walker {
        final EntityBogie probe;
        float heading;
        final Set<TileEntityLargeRailCore> cores;

        Walker(Level level, double[] p, float heading, Set<TileEntityLargeRailCore> cores) {
            this.probe = new EntityBogie(level);
            this.probe.placeAt(p[0], p[1], p[2], heading, 0.0F);
            this.heading = heading;
            this.cores = cores;
            this.noteCore();
        }

        double[] pos() {
            return new double[]{this.probe.getX(), this.probe.getY(), this.probe.getZ()};
        }

        private void noteCore() {
            TileEntityLargeRailCore core = this.probe.getCurrentRailObj();
            if (core != null) this.cores.add(core);
        }

        /** the walk stopped where the rail goes on into a chunk / rail core that is not loaded (not the end of the track) */
        boolean unloaded;

        boolean step() {
            float railYaw = this.probe.getRailYawHere();
            if (Float.isNaN(railYaw)) {
                this.unloaded = this.probe.isRailCoreLoading();
                return false;
            }
            this.noteCore();
            double sign = Math.abs(NGTMath.wrapAngle(this.heading - railYaw)) <= 90.0F ? 1.0D : -1.0D;
            double ox = this.probe.getX(), oy = this.probe.getY(), oz = this.probe.getZ();
            float oyaw = this.probe.getYRot(), opitch = this.probe.getXRot();
            // a step that comes back to where it started is a section boundary (AppleExtended sections: the block past the
            // end of a section can still be the section's own) or the end of the track: tried again with longer steps
            // across it (up to 2 m); the end of the track stays where it is
            for (double m = 1.0D; m <= 8.0D; m *= 2.0D) {
                if (m > 1.0D) this.probe.placeAt(ox, oy, oz, oyaw, opitch);
                double ax = ox + Math.sin(Math.toRadians(railYaw)) * sign * STEP * m, az = oz + Math.cos(Math.toRadians(railYaw)) * sign * STEP * m;
                if (!this.probe.moveAlongRail(sign * STEP * m)) {
                    this.unloaded = this.probe.isRailCoreLoading()
                            || !this.probe.level().hasChunkAt(BlockPos.containing(ax, oy, az));
                    if (this.unloaded) return false;
                    continue;
                }
                double dx = this.probe.getX() - ox, dz = this.probe.getZ() - oz;
                if (Math.sqrt(dx * dx + dz * dz) < STEP * 0.25D) continue;
                this.noteCore();
                float moveYaw = (float) Math.toDegrees(Math.atan2(dx, dz));
                float here = this.probe.getRailYawHere();
                if (Float.isNaN(here)) {
                    this.heading = moveYaw;
                } else {
                    this.heading = Math.abs(NGTMath.wrapAngle(moveYaw - here)) <= 90.0F ? here : NGTMath.wrapAngle(here + 180.0F);
                }
                return true;
            }
            this.probe.placeAt(ox, oy, oz, oyaw, opitch);
            return false;
        }

        /**
         * walks on until the straight distance from {@code from} is {@code len}: that point on the rail (between the
         * last two steps), or null when the rail ends first ({@link #short_} then has how much was missing)
         */
        double[] chord(double[] from, double len) {
            double[] prev = this.pos();
            int limit = (int) (len / STEP) * 4 + 64;
            for (int i = 0; i <= limit; ++i) {
                double[] now = this.pos();
                double d = dist(now, from);
                if (d >= len) {
                    double dp = dist(prev, from);
                    double t = d - dp > 1.0E-6 ? (len - dp) / (d - dp) : 1.0D;
                    t = Math.max(0.0D, Math.min(1.0D, t));
                    return new double[]{prev[0] + (now[0] - prev[0]) * t, prev[1] + (now[1] - prev[1]) * t, prev[2] + (now[2] - prev[2]) * t};
                }
                prev = now;
                if (!this.step()) {
                    this.short_ = len - dist(this.pos(), from);
                    return null;
                }
            }
            this.short_ = len;
            return null;
        }

        double short_;
    }

    private static double dist(double[] a, double[] b) {
        double dx = a[0] - b[0], dy = a[1] - b[1], dz = a[2] - b[2];
        return Math.sqrt(dx * dx + dy * dy + dz * dz);
    }

    /** a placed car's position and rotation (RTM yaw / pitch), the body between its bogies */
    private static double[] body(CarGeo g, double[] front, double[] back) {
        double[] b0 = g.frontId == 0 ? front : back;
        double[] b1 = g.frontId == 0 ? back : front;
        float[][] bp = g.cfg.getBogiePos();
        double lf = bp[0][2], lb = bp[1][2];
        double d0 = Math.abs(lf - lb) < 1.0E-4 ? 0.5D : Math.abs(lf) / Math.abs(lf - lb);
        double x = b0[0] + (b1[0] - b0[0]) * d0;
        double y = (b0[1] + b1[1]) * 0.5D;
        double z = b0[2] + (b1[2] - b0[2]) * d0;
        double x0 = b0[0] - b1[0], y0 = b0[1] - b1[1], z0 = b0[2] - b1[2];
        float yaw = NGTMath.wrapAngle((float) Math.toDegrees(Math.atan2(x0, z0)));
        float pitch = NGTMath.wrapAngle((float) Math.toDegrees(Math.atan2(y0, Math.sqrt(x0 * x0 + z0 * z0))));
        return new double[]{x, y, z, yaw, pitch};
    }

    /** the outcome of {@link #place} (null message key = placed) */
    public record Result(int placed, String messageKey, Object[] args) {
    }

    /**
     * places {@code plan} at the rail at {@code pos}; tells the player why when it cannot. Server thread.
     */
    public static Result place(ServerPlayer player, FormationPlan plan, BlockPos pos) {
        Level level = player.level();
        Result r = placeQuietly(level, player, plan, pos, -player.getYRot());
        if (r.messageKey != null) {
            NGTLog.sendChatMessage(player, r.messageKey, r.args);
        } else {
            NGTLog.sendChatMessage(player, "rtmr.formation.placed", r.placed);
        }
        return r;
    }

    /** {@link #place} without messages; {@code yaw} = the RTM yaw car 1 faces (a player's -getYRot()) */
    public static Result placeQuietly(Level level, Player player, FormationPlan plan, BlockPos pos, float yaw) {
        if (plan.cars.isEmpty()) return new Result(0, "rtmr.formation.empty", new Object[0]);
        if (plan.cars.size() > RTMConfig.formationToolMaxCars) {
            return new Result(0, "rtmr.formation.too_many", new Object[]{plan.cars.size(), RTMConfig.formationToolMaxCars});
        }
        List<CarGeo> geo = new ArrayList<>();
        List<String> missing = new ArrayList<>();
        for (FormationPlan.Car car : plan.cars) {
            TrainConfig cfg = FormationPlan.config(car.model);
            if (cfg == null) {
                if (!missing.contains(car.model)) missing.add(car.model);
                geo.add(null);
            } else {
                geo.add(new CarGeo(cfg, car.reversed));
            }
        }
        if (!missing.isEmpty()) return new Result(0, "rtmr.formation.missing", new Object[]{String.join(", ", missing)});

        RailMap railmap = TileEntityLargeRailBase.getRailMapFromCoordinates(level, player, pos.getX(), pos.getY(), pos.getZ());
        if (railmap == null) return new Result(0, "rtmr.formation.no_rail", new Object[0]);
        ItemTrain.PosRotation pr = ItemTrain.computePosRotation(railmap, pos.getX(), pos.getZ(), yaw);
        double[] start = {pr.posX, pr.posY, pr.posZ};

        // the bogie points: [car][0] the car-1 side bogie, [car][1] the other one
        Set<TileEntityLargeRailCore> cores = Collections.newSetFromMap(new IdentityHashMap<>());
        double[][][] pts = new double[plan.cars.size()][2][];
        Walker ahead = new Walker(level, start, pr.yaw, cores);
        CarGeo g0 = geo.get(0);
        pts[0][0] = ahead.chord(start, g0.frontOff);
        if (pts[0][0] == null) return shortBy(ahead, ahead.short_ + remaining(geo, 0, false));
        Walker back = new Walker(level, pts[0][0], NGTMath.wrapAngle(pr.yaw + 180.0F), cores);
        for (int i = 0; i < geo.size(); ++i) {
            CarGeo g = geo.get(i);
            if (i > 0) {
                CarGeo p = geo.get(i - 1);
                double gap = (p.half - p.backOff) + (g.half - g.frontOff);
                pts[i][0] = back.chord(pts[i - 1][1], Math.max(gap, STEP));
                if (pts[i][0] == null) return shortBy(back, back.short_ + remaining(geo, i, false));
            }
            pts[i][1] = back.chord(pts[i][0], Math.max(g.span, STEP));
            if (pts[i][1] == null) return shortBy(back, back.short_ + remaining(geo, i, true));
        }
        // the rear coupler of the last car must be on the rail too (as a single car needs the room behind it)
        CarGeo last = geo.get(geo.size() - 1);
        if (back.chord(pts[geo.size() - 1][1], Math.max(last.half - last.backOff, STEP)) == null) return shortBy(back, back.short_);

        double[][] bodies = new double[geo.size()][];
        for (int i = 0; i < geo.size(); ++i) bodies[i] = body(geo.get(i), pts[i][0], pts[i][1]);

        Entity obstacle = findObstacle(level, player, geo, bodies, cores);
        if (obstacle != null) return new Result(0, "message.train.obstacle", new Object[]{obstacle.toString()});

        List<EntityTrainBase> trains = new ArrayList<>();
        for (int i = 0; i < geo.size(); ++i) {
            FormationPlan.Car car = plan.cars.get(i);
            EntityTrainBase t = newTrain(level, geo.get(i).cfg.getSubType());
            double[] b = bodies[i];
            t.setPositionAndRotation(b[0], b[1], b[2], (float) b[3], (float) b[4]);
            if (!car.state.isEmpty()) {
                t.getResourceState().readFromNBT(FormationPlan.cleanState(car.state));
            }
            t.getResourceState().setResourceName(car.model);
            t.spawnTrain(level);
            t.updateResourceState();
            trains.add(t);
        }
        // coupled as RTM couples two touching cars (EntityTrainBase#connectTrain without the sound / message)
        for (int i = 0; i + 1 < trains.size(); ++i) {
            EntityTrainBase a = trains.get(i), b = trains.get(i + 1);
            a.getFormation().connectTrain(a, b, geo.get(i).backId, geo.get(i + 1).frontId, b.getFormation());
        }
        EntityTrainBase first = trains.get(0);
        first.setVehicleState(TrainState.TrainStateType.Role, TrainState.Role_Front.data);
        if (first.getFormation() != null) first.getFormation().setSpeed(0.0F);
        first.setEmergencyBrake();
        RTMCore.LOGGER.info("[formation] {} placed {} cars at {} {} {}", player == null ? "-" : player.getName().getString(),
                trains.size(), String.format(Locale.ROOT, "%.1f", start[0]), String.format(Locale.ROOT, "%.1f", start[1]), String.format(Locale.ROOT, "%.1f", start[2]));
        return new Result(trains.size(), null, new Object[0]);
    }

    private static Result shortBy(Walker w, double metres) {
        if (w.unloaded) return new Result(0, "rtmr.formation.rail_loading", new Object[0]);
        return new Result(0, "rtmr.formation.short", new Object[]{String.format(Locale.ROOT, "%.1f", Math.max(0.1D, metres))});
    }

    /** the rail length still needed after the walk stopped at car {@code from} (in its gap when not {@code inCar}, else between its bogies) */
    private static double remaining(List<CarGeo> geo, int from, boolean inCar) {
        double sum = inCar ? 0.0D : geo.get(from).span;
        for (int k = from + 1; k < geo.size(); ++k) {
            CarGeo p = geo.get(k - 1), g = geo.get(k);
            sum += (p.half - p.backOff) + (g.half - g.frontOff) + g.span;
        }
        CarGeo last = geo.get(geo.size() - 1);
        return sum + (last.half - last.backOff);
    }

    /** a vehicle on these rails where one of the new cars would stand (ItemTrain#checkObstacle for every car) */
    private static Entity findObstacle(Level level, Player player, List<CarGeo> geo, double[][] bodies, Set<TileEntityLargeRailCore> cores) {
        for (int i = 0; i < geo.size(); ++i) {
            double[] b = bodies[i];
            double r = geo.get(i).half + 4.0D;
            AABB box = new AABB(b[0] - r, b[1] - 4.0D, b[2] - r, b[0] + r, b[1] + 8.0D, b[2] + r);
            for (Entity e : level.getEntities(player, box)) {
                double reach;
                if (e instanceof EntityTrainBase t && t.getResourceState().getConfigSet() != null) {
                    reach = geo.get(i).half + ((TrainConfig) t.getResourceState().getConfigSet().getConfig()).trainDistance - 0.5D;
                } else if (e instanceof EntityBogie || e instanceof EntityVehiclePart) {
                    reach = geo.get(i).half;
                } else {
                    continue;
                }
                double dx = e.getX() - b[0], dy = e.getY() - b[1], dz = e.getZ() - b[2];
                if (dx * dx + dy * dy + dz * dz >= reach * reach) continue;
                TileEntityLargeRailBase rail = TileEntityLargeRailBase.getRailFromCoordinates(level, e.getX(), e.getY() + 2.0D, e.getZ(), level.getMinBuildHeight());
                TileEntityLargeRailCore core = rail == null ? null : rail.getRailCore();
                if (core != null && cores.contains(core)) return e;
            }
        }
        return null;
    }

    /** the entity of a train kind (ItemTrain#getTrain by the model's own kind) */
    public static EntityTrainBase newTrain(Level level, String subType) {
        return switch (subType == null ? "" : subType) {
            case "EC" -> new EntityTrainElectricCar(level, "");
            case "CC" -> new EntityFreightCar(level, "");
            case "TC" -> new EntityTanker(level, "");
            case "Test" -> new EntityTrainTest(level, "");
            default -> new EntityTrainDieselCar(level, "");
        };
    }
}
