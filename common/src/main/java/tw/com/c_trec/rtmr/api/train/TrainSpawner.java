package tw.com.c_trec.rtmr.api.train;

import jp.ngt.ngtlib.math.NGTMath;
import jp.ngt.rtm.RTMResource;
import jp.ngt.rtm.entity.train.EntityBogie;
import jp.ngt.rtm.entity.train.EntityFreightCar;
import jp.ngt.rtm.entity.train.EntityTanker;
import jp.ngt.rtm.entity.train.EntityTrainBase;
import jp.ngt.rtm.entity.train.EntityTrainDieselCar;
import jp.ngt.rtm.entity.train.EntityTrainElectricCar;
import jp.ngt.rtm.entity.train.EntityTrainTest;
import jp.ngt.rtm.modelpack.ModelPackManager;
import jp.ngt.rtm.modelpack.cfg.ModelConfig;
import jp.ngt.rtm.modelpack.cfg.TrainConfig;
import jp.ngt.rtm.modelpack.modelset.ModelSetTrain;
import jp.ngt.rtm.modelpack.modelset.ResourceSet;
import jp.ngt.rtm.rail.TileEntityLargeRailBase;
import jp.ngt.rtm.rail.util.RailMap;
import net.minecraft.world.level.Level;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.Consumer;

/**
 * Add-on extension point: train models and cars placed by code. RTM itself never calls it.
 * <ul>
 * <li>{@link #listModels}: the loaded train models of a type (EC / DC / CC / TC / Test) with their car length, bogie
 * positions and bogie models, read from the model configs (both sides; the client sees the server's models in
 * multiplayer).</li>
 * <li>{@link #spawnCar}: one car of a model put on the rail under a position, facing a direction, like a train item
 * places it (the formation of one car, its bogies spawn on its first tick). No obstacle check and no item is used.</li>
 * </ul>
 */
public final class TrainSpawner {
    private TrainSpawner() {
    }

    /**
     * A train model as its config describes it.
     *
     * @param name           the model name (the resource name used by the car's ResourceState)
     * @param subType        "EC", "DC", "CC", "TC" or "Test" (TrainConfig trainType)
     * @param carLength      the length of the car between its coupler faces: 2 x trainDistance (blocks)
     * @param trainDistance  half of carLength: the distance from the car's center to its coupler face (TrainConfig)
     * @param bogiePos       the two bogie positions relative to the car's center ({x, y, z}, z = along the car;
     *                       slot 0 is the front, positive z), a copy
     * @param bogieModelFile the bogie model file of slot 0 / 1 (TrainConfig bogieModel3 modelFile; may be null)
     */
    public record TrainModelInfo(String name, String subType, float carLength, float trainDistance, float[][] bogiePos,
                                 String[] bogieModelFile) {
    }

    /**
     * The loaded train models of a type, sorted by name.
     *
     * @param subType "EC", "DC", "CC", "TC", "Test" (case is ignored), or null for every train model
     */
    public static List<TrainModelInfo> listModels(String subType) {
        List<TrainModelInfo> list = new ArrayList<>();
        if (RTMResource.TRAIN_EC == null) {
            return list;
        }
        // the map getResourceSet reads (getModelListUnconstructed reads the client copy on a dedicated server too)
        boolean client = jp.ngt.ngtlib.util.NGTUtil.isSMP() && !jp.ngt.ngtlib.util.NGTUtil.isServer();
        java.util.Map<String, ResourceSet> map = (client ? ModelPackManager.INSTANCE.smpModelSetMap : ModelPackManager.INSTANCE.allModelSetMap)
                .get(RTMResource.TRAIN_EC.parent != null ? RTMResource.TRAIN_EC.parent : RTMResource.TRAIN_EC);
        List<ResourceSet> sets = map == null ? new ArrayList<>() : new ArrayList<>(map.values());
        sets.sort(java.util.Comparator.comparing(s -> String.valueOf(s.getConfig().getName())));
        for (ResourceSet set : sets) {
            if (!(set.getConfig() instanceof TrainConfig cfg) || set.isDummy()) {
                continue;
            }
            String type = cfg.getSubType();
            if (subType != null && (type == null || !type.equalsIgnoreCase(subType))) {
                continue;
            }
            list.add(info(cfg));
        }
        return Collections.unmodifiableList(list);
    }

    /** the model of this name (any train type), null when there is none */
    public static TrainModelInfo getModel(String name) {
        for (TrainModelInfo info : listModels(null)) {
            if (info.name().equals(name)) {
                return info;
            }
        }
        return null;
    }

    private static TrainModelInfo info(TrainConfig cfg) {
        float[][] src = cfg.getBogiePos();
        float[][] pos = new float[src.length][];
        for (int i = 0; i < src.length; ++i) {
            pos[i] = src[i].clone();
        }
        String[] files = new String[2];
        for (int i = 0; i < 2; ++i) {
            try {
                ModelConfig.ModelSource source = cfg.getBogieModel(i);
                files[i] = source == null ? null : source.modelFile;
            } catch (RuntimeException e) {
                files[i] = null;
            }
        }
        return new TrainModelInfo(cfg.getName(), cfg.getSubType(), cfg.trainDistance * 2.0F, cfg.trainDistance, pos, files);
    }

    /**
     * Server: one car of the model on the rail nearest to (x, z) under (x, y, z), at the rail point nearest to (x, z),
     * facing along the rail the direction nearest to {@code yaw}.
     *
     * @param yaw         RTM yaw of the car's front (slot 0 side); a player's view direction is {@code -player.getYRot()}
     *                    (what ItemTrain passes)
     * @param beforeSpawn called with the car after its model, position and rotation are set and before it is added to
     *                    the world (write {@link tw.com.c_trec.rtmr.entity.train.ext.TrainAddonData} here so the first
     *                    sync already carries it); may be null
     * @return the car, or null on the client, for an unknown model, or without a rail there
     */
    public static EntityTrainBase spawnCar(Level level, String modelName, double x, double y, double z, float yaw,
                                           Consumer<EntityTrainBase> beforeSpawn) {
        if (level.isClientSide || modelName == null || getModel(modelName) == null) {
            return null; // getResourceSet hands out a stand-in set for an unknown name: only listed models
        }
        ModelSetTrain set = ModelPackManager.INSTANCE.getResourceSet(RTMResource.TRAIN_EC, modelName);
        if (set == null || set.isDummy() || !modelName.equals(set.getConfig().getName())) {
            return null; // getResourceSet hands out a default set for an unknown name
        }
        RailMap rm = TileEntityLargeRailBase.getRailMapFromCoordinates(level, null, x, y, z);
        if (rm == null) {
            return null;
        }
        // as ItemTrain#computePosRotation, with the exact position and a finer split (ItemTrain: 128 per rail)
        int split = Math.max(128, (int) (rm.getLength() * 32.0D));
        int index = rm.getNearlestPoint(split, x, z);
        float railYaw = NGTMath.wrapAngle(rm.getRailYaw(split, index));
        float carYaw = EntityBogie.fixBogieYaw(yaw, railYaw);
        float carPitch = EntityBogie.fixBogiePitch(rm.getRailPitch(split, index), railYaw, carYaw);
        double[] posZX = rm.getRailPos(split, index);
        double py = rm.getRailHeight(split, index);

        EntityTrainBase car = newCar(level, set.getConfig().getSubType());
        car.setPositionAndRotation(posZX[1], py, posZX[0], carYaw, carPitch);
        car.getResourceState().setResourceName(modelName);
        if (beforeSpawn != null) {
            beforeSpawn.accept(car);
        }
        car.spawnTrain(level);
        car.updateResourceState();
        return car;
    }

    /** the car entity of a train type, as ItemTrain#getTrain */
    private static EntityTrainBase newCar(Level level, String subType) {
        if (subType == null) {
            return new EntityTrainDieselCar(level, "");
        }
        switch (subType) {
            case "EC":
                return new EntityTrainElectricCar(level, "");
            case "CC":
                return new EntityFreightCar(level, "");
            case "TC":
                return new EntityTanker(level, "");
            case "Test":
                return new EntityTrainTest(level, "");
            default:
                return new EntityTrainDieselCar(level, "");
        }
    }
}
