package tw.com.c_trec.rtmr.formation.client;

import jp.ngt.ngtlib.math.NGTMath;
import jp.ngt.ngtlib.renderer.GLHelper;
import jp.ngt.rtm.entity.train.EntityBogie;
import jp.ngt.rtm.entity.train.EntityTrainBase;
import jp.ngt.rtm.entity.train.RenderBogie;
import jp.ngt.rtm.entity.train.util.Formation;
import jp.ngt.rtm.entity.train.util.FormationManager;
import jp.ngt.rtm.entity.train.util.TrainState;
import jp.ngt.rtm.entity.vehicle.RenderVehicleBase;
import jp.ngt.rtm.modelpack.cfg.TrainConfig;
import jp.ngt.rtm.modelpack.modelset.ModelSetTrain;
import jp.ngt.rtm.modelpack.modelset.ResourceSet;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.entity.EntityRenderer;
import org.joml.Matrix4f;
import tw.com.c_trec.rtmr.formation.FormationPlacer;
import tw.com.c_trec.rtmr.formation.FormationPlan;
import tw.com.c_trec.rtmr.ngtlib.renderer.compat.GL11;
import tw.com.c_trec.rtmr.ngtlib.renderer.compat.LegacyGL;
import tw.com.c_trec.rtmr.ngtlib.renderer.compat.LegacyTranslucentPass;
import tw.com.c_trec.rtmr.ngtlib.renderer.compat.MinecraftForgeClient;

import java.util.ArrayList;
import java.util.List;
import java.util.function.IntPredicate;

/**
 * Formation tool, client side: the cars of a formation screen's preview. Every car is a real train entity
 * of its kind with its two bogies and the formation they make, as the placed formation will be (car 1 the control
 * car, the others coupled behind it, emergency brake) - only never added to the level: its DataMap stays local, it
 * makes no sounds and sends nothing. The cars stand in a straight line along -x from the base point (car 1 there,
 * facing +x), so pack render scripts get a car that is not null and read its states, its formation and its
 * neighbours as on the rails. Drawn through the vehicle / bogie renderers into a legacy GL section of the screen.
 */
@Environment(EnvType.CLIENT)
public final class PreviewTrain {
    /** formation ids of previews: below every real one (real ids are the time in milliseconds) */
    private static long nextFormationId = -1_000_000L;

    public static final class Car {
        public final EntityTrainBase train;
        public final EntityBogie[] bogies = new EntityBogie[2];
        /** the body centre along the line (blocks from the base point, car 1 = 0, the others negative) */
        public final double s;
        /** half the coupled length (TrainConfig#trainDistance) */
        public final double half;
        /** no pack has this car's model */
        public final boolean missing;
        public final TrainConfig cfg;

        Car(EntityTrainBase train, double s, double half, boolean missing, TrainConfig cfg) {
            this.train = train;
            this.s = s;
            this.half = half;
            this.missing = missing;
            this.cfg = cfg;
        }
    }

    public final List<Car> cars = new ArrayList<>();
    public final double baseX, baseY, baseZ;
    private Formation formation;
    private long formationId;

    public PreviewTrain(ClientLevel level, FormationPlan plan, double baseX, double baseY, double baseZ) {
        this.baseX = baseX;
        this.baseY = baseY;
        this.baseZ = baseZ;
        double s = 0.0D, prevHalf = 0.0D;
        for (int i = 0; i < plan.cars.size(); ++i) {
            FormationPlan.Car car = plan.cars.get(i);
            ResourceSet set = FormationPlan.trainSet(car.model);
            TrainConfig cfg = set == null ? TrainConfig.getDummyConfig() : (TrainConfig) set.getConfig();
            double half = cfg.trainDistance;
            if (i > 0) s -= prevHalf + half;
            prevHalf = half;
            EntityTrainBase t = FormationPlacer.newTrain(level, cfg.getSubType());
            t.rtmrPreview = true;
            t.getResourceState().dataMap.localOnly = true;
            float yaw = car.reversed ? -90.0F : 90.0F;
            t.setPositionAndRotation(baseX + s, baseY, baseZ, yaw, 0.0F);
            if (!car.state.isEmpty()) {
                t.getResourceState().readFromNBT(FormationPlan.cleanState(car.state));
            }
            t.getResourceState().setResourceName(car.model);
            t.getResourceState().dataMap.localOnly = true;
            t.setOldPosAndRot();
            Car c = new Car(t, s, half, set == null, cfg);
            float[][] bp = cfg.getBogiePos();
            for (int id = 0; id < 2; ++id) {
                EntityBogie b = new EntityBogie(level, (byte) id, t);
                b.setTrain(t);
                double bz = bp[id][2], bx = bp[id][0], by = bp[id][1];
                double rad = Math.toRadians(yaw);
                double wx = baseX + s + Math.sin(rad) * bz + Math.cos(rad) * bx;
                double wz = baseZ + Math.cos(rad) * bz - Math.sin(rad) * bx;
                b.placeAt(wx, baseY + by, wz, id == 0 ? yaw : NGTMath.wrapAngle(yaw + 180.0F), 0.0F);
                b.setOldPosAndRot();
                t.bogieController.setBogieRef(id, b);
                c.bogies[id] = b;
            }
            this.cars.add(c);
        }
        if (!this.cars.isEmpty()) {
            this.formationId = nextFormationId--;
            this.formation = new Formation(this.formationId, this.cars.size());
            for (int i = 0; i < this.cars.size(); ++i) {
                Car c = this.cars.get(i);
                int dir = FormationPlacer.frontBogieId(c.cfg, plan.cars.get(i).reversed) == 0 ? 0 : 1;
                this.formation.setTrain(c.train, i, dir);
                c.train.setFormation(this.formation);
            }
            // as FormationPlacer leaves a placed formation: coupled (every car centre), car 1 the control car, EB
            for (Car c : this.cars) {
                c.train.setTrainStateData_NoSync(TrainState.TrainStateType.Role, TrainState.Role_Center.data);
            }
            EntityTrainBase first = this.cars.get(0).train;
            first.setVehicleState(TrainState.TrainStateType.Role, TrainState.Role_Front.data);
            this.formation.setSpeed(0.0F);
            first.setEmergencyBrake();
        }
    }

    /** total coupled length (blocks) */
    public double length() {
        double sum = 0.0D;
        for (Car c : this.cars) sum += c.half * 2.0D;
        return sum;
    }

    /** the line position of car {@code i}'s car-1 end coupler / far end coupler */
    public double frontEnd(int i) {
        Car c = this.cars.get(i);
        return c.s + c.half;
    }

    public double backEnd(int i) {
        Car c = this.cars.get(i);
        return c.s - c.half;
    }

    public void tick() {
        for (Car c : this.cars) {
            try {
                c.train.rtmrPreviewTick();
            } catch (RuntimeException e) {
                // a pack's state hook failing must not close the screen
            }
        }
    }

    /**
     * draws the cars {@code which} accepts in the legacy GL section started with {@code view} (the screen's pose,
     * origin at the focus point {@code fx/fy/fz} of the line)
     */
    public void render(Matrix4f view, double fx, double fy, double fz, float partialTicks, IntPredicate which) {
        Minecraft mc = Minecraft.getInstance();
        for (int pass = 0; pass < 2; ++pass) {
            LegacyGL.begin(view, false);
            try {
                MinecraftForgeClient.setRenderPass(pass);
                if (pass == 0) {
                    RenderVehicleBase.beginLegacyEntityState(LightTexture.FULL_BRIGHT);
                } else {
                    LegacyTranslucentPass.beginState(LightTexture.FULL_BRIGHT);
                }
                for (int i = 0; i < this.cars.size(); ++i) {
                    if (!which.test(i)) continue;
                    Car c = this.cars.get(i);
                    EntityRenderer<?> r = mc.getEntityRenderDispatcher().getRenderer(c.train);
                    if (r instanceof RenderVehicleBase rv) {
                        rv.renderForPreview(c.train, c.train.getX() - fx, c.train.getY() - fy, c.train.getZ() - fz, partialTicks);
                    }
                    if (pass == 0 && c.train.getResourceState().getResourceSet() instanceof ModelSetTrain) {
                        for (EntityBogie b : c.bogies) {
                            EntityRenderer<?> rb = mc.getEntityRenderDispatcher().getRenderer(b);
                            if (rb instanceof RenderBogie bogieRenderer) {
                                bogieRenderer.renderForPreview(b, b.getX() - fx, b.getY() - fy, b.getZ() - fz, partialTicks);
                            }
                        }
                    }
                }
            } catch (RuntimeException e) {
                // a pack script / renderer failure is reported by the script layer; the screen keeps working
                jp.ngt.rtm.RTMCore.LOGGER.debug("[formation] preview render failed", e);
            } finally {
                MinecraftForgeClient.setRenderPass(-1);
                GL11.glDepthMask(true);
                GLHelper.endLightGradientState();
                LegacyGL.endLightmapTexGen();
                LegacyGL.end();
                LegacyGL.restoreVanillaState();
            }
        }
    }

    /** removes the preview formation and what the renderers keep for these cars */
    public void dispose() {
        if (this.formation != null) {
            FormationManager.getInstance().removeFormation(this.formationId);
            this.formation = null;
        }
        for (Car c : this.cars) {
            forget(c.train);
            c.train.renderCache = null;
            for (EntityBogie b : c.bogies) {
                if (b != null) forget(b);
            }
        }
    }

    private static void forget(net.minecraft.world.entity.Entity e) {
        ResourceSet set = e instanceof EntityTrainBase t ? t.getResourceState().getResourceSet()
                : e instanceof EntityBogie b && b.getTrain() != null ? b.getTrain().getResourceState().getResourceSet() : null;
        if (set instanceof ModelSetTrain ms) {
            if (ms.modelObj != null && ms.modelObj.renderer != null) ms.modelObj.renderer.rtmrForget(e, e.getId());
            if (ms.bogieModels != null) {
                for (jp.ngt.rtm.render.ModelObject mo : ms.bogieModels) {
                    if (mo != null && mo.renderer != null) mo.renderer.rtmrForget(e, e.getId());
                }
            }
        }
    }
}
