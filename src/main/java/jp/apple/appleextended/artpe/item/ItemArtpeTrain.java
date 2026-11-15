/*
 *
 *  * AppleExtended
 *  *
 *  * Original code (c) 2020 anatawa12 and other contributors.
 *  * Modifications (c) 2026 Applepie.
 *  *
 *  * This file is part of AppleExtended, which is a derivative work of fixRTM.
 *  * Both are licensed under the GNU Lesser General Public License version 3.
 *  * See LICENSE.txt in the mod root for full license text.
 *
 *
 */

package jp.apple.appleextended.artpe.item;

import jp.ngt.ngtlib.math.NGTMath;
import jp.ngt.rtm.RTMResource;
import jp.ngt.rtm.entity.train.EntityBogie;
import jp.ngt.rtm.entity.train.EntityFreightCar;
import jp.ngt.rtm.entity.train.EntityTanker;
import jp.ngt.rtm.entity.train.EntityTrainBase;
import jp.ngt.rtm.entity.train.EntityTrainDieselCar;
import jp.ngt.rtm.entity.train.EntityTrainElectricCar;
import jp.ngt.rtm.entity.train.EntityTrainTest;
import jp.ngt.rtm.entity.train.util.Formation;
import jp.ngt.rtm.entity.train.util.FormationEntry;
import jp.ngt.rtm.entity.train.util.TrainState.TrainStateType;
import jp.ngt.rtm.modelpack.ModelPackManager;
import jp.ngt.rtm.modelpack.cfg.TrainConfig;
import jp.ngt.rtm.modelpack.modelset.ModelSetVehicleBase;
import jp.ngt.rtm.rail.TileEntityLargeRailBase;
import jp.ngt.rtm.rail.util.RailMap;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;

/**
 * The formation item made by the formation maker: NBT "formations" (model, index, dir, pos_z = offset along the
 * rail) + "State". Right-click on a rail places every car along the rail (following connected rails), as one
 * formation. 1.12: plain Item, max stack 1, no creative tab. Formation#reallocation / #sendPacket are private RTM
 * methods, called by reflection as in 1.12 (RTM names are not remapped).
 */
@SuppressWarnings({"rawtypes", "unchecked"})
public class ItemArtpeTrain extends Item {
    private static final AtomicLong lastId = new AtomicLong(0);

    private static final int SEARCH_SPLIT = 2048;

    private static final int POS_SPLIT = 2048;

    public ItemArtpeTrain() {
        super(new Item.Properties().stacksTo(1));
    }

    public static List<TrainSet> getFormationFromItem(ItemStack stack) {
        List<TrainSet> list = new ArrayList<>();
        if (stack.hasTag()) {
            ListTag tagList = stack.getTag().getList("formations", Tag.TAG_COMPOUND);
            for (int i = 0; i < tagList.size(); ++i) {
                list.add(TrainSet.readFromNBT(tagList.getCompound(i)));
            }
        }
        return list;
    }

    public static void spawnFormation(Level world, ItemStack stack, BlockPos pos, Player player) {
        if (world.isClientSide) return;

        ItemArtpeTrain inst = (ItemArtpeTrain) stack.getItem();
        RailMap rm0 = inst.findRailMap(world, player, pos.getX(), pos.getY(), pos.getZ());
        if (rm0 == null) return;

        List<TrainSet> trainSets = getFormationFromItem(stack);
        if (trainSets.isEmpty()) return;

        int startIndex = rm0.getNearlestPoint(SEARCH_SPLIT, pos.getX() + 0.5D, pos.getZ() + 0.5D);
        double startDist = rm0.getLength() * ((double) startIndex / SEARCH_SPLIT);

        float railYawAtStart = NGTMath.wrapAngle(rm0.getRailYaw(SEARCH_SPLIT, startIndex));
        float fixedYaw = EntityBogie.fixBogieYaw(-player.getYRot(), railYawAtStart);
        boolean isReverse = Math.abs(NGTMath.wrapAngle(fixedYaw - railYawAtStart)) > 90.0F;
        double dirMul = isReverse ? -1.0D : 1.0D;

        long formationId = inst.getUniqueId();
        Formation formation = new Formation(formationId, trainSets.size());
        RailContext ctx = new RailContext(rm0, startDist);
        float prevYaw = fixedYaw;

        for (int i = 0; i < trainSets.size(); i++) {
            TrainSet set = trainSets.get(i);
            double offsetFromStart = set.posZ * dirMul;
            double targetDist = startDist + offsetFromStart;
            PosRotation pr = inst.resolvePos(world, player, ctx, targetDist, prevYaw, dirMul);
            prevYaw = pr.yaw;

            spawnCar(world, inst, formation, set, i, pr);
        }

        finishFormation(formation);

        if (!player.getAbilities().instabuild) stack.shrink(1);
    }

    public static void spawnFormation(Level world, ItemStack stack, BlockPos railPos, float spawnYaw) {
        if (world.isClientSide) return;

        ItemArtpeTrain inst = (ItemArtpeTrain) stack.getItem();

        RailMap rm0 = inst.findRailMap(world, null, railPos.getX(), railPos.getY(), railPos.getZ());
        if (rm0 == null) return;

        List<TrainSet> trainSets = getFormationFromItem(stack);
        if (trainSets.isEmpty()) return;

        int startIndex = rm0.getNearlestPoint(SEARCH_SPLIT, railPos.getX() + 0.5D, railPos.getZ() + 0.5D);
        double startDist = rm0.getLength() * ((double) startIndex / SEARCH_SPLIT);

        float railYawAtStart = NGTMath.wrapAngle(rm0.getRailYaw(SEARCH_SPLIT, startIndex));
        float fixedYaw = EntityBogie.fixBogieYaw(spawnYaw, railYawAtStart);

        boolean isReverse = Math.abs(NGTMath.wrapAngle(fixedYaw - railYawAtStart)) > 90.0F;
        double dirMul = isReverse ? -1.0D : 1.0D;

        long formationId = inst.getUniqueId();
        Formation formation = new Formation(formationId, trainSets.size());
        RailContext ctx = new RailContext(rm0, startDist);
        float prevYaw = fixedYaw;

        for (int i = 0; i < trainSets.size(); i++) {
            TrainSet set = trainSets.get(i);
            double offsetFromStart = set.posZ * dirMul;
            double targetDist = startDist + offsetFromStart;

            PosRotation pr = inst.resolvePos(world, null, ctx, targetDist, prevYaw, dirMul);
            prevYaw = pr.yaw;

            spawnCar(world, inst, formation, set, i, pr);
        }

        finishFormation(formation);
    }

    /** the per-car part, identical in the three 1.12 copies (spawnFormation x2, onItemUse) */
    private static void spawnCar(Level world, ItemArtpeTrain inst, Formation formation, TrainSet set, int i, PosRotation pr) {
        EntityTrainBase train = inst.createTrainEntity(world, set.modelName);
        int entryDir = set.dir;
        float finalYaw = pr.yaw + (entryDir == 1 ? 180.0F : 0.0F);

        train.setPositionAndRotation(pr.posX, pr.posY, pr.posZ, finalYaw, pr.pitch);
        train.rotationRoll = pr.roll;
        train.prevRotationRoll = pr.roll;

        world.addFreshEntity(train); // 1.12 World#spawnEntity

        train.getResourceState().setResourceName(set.modelName);
        train.setTrainStateData_NoSync(TrainStateType.Role, (byte) 1);
        train.setTrainStateData_NoSync(TrainStateType.Notch, (byte) -8);
        train.setTrainStateData_NoSync(TrainStateType.Direction, (byte) entryDir);
        train.setTrainStateData_NoSync(TrainStateType.ChunkLoader, (byte) 1);
        train.setSpeed_NoSync(0.0F);

        // 1.12 prevPosX = lastTickPosX = posX
        train.xo = train.xOld = train.getX();
        train.yo = train.yOld = train.getY();
        train.zo = train.zOld = train.getZ();

        if (train.existBogies()) {
            train.getBogie(0).isActivated = true;
            train.getBogie(1).isActivated = true;
        }

        FormationEntry entry = new FormationEntry(train, i, entryDir);
        formation.entries[i] = entry;
        train.setFormation(formation);
        train.updateResourceState();
    }

    private static void finishFormation(Formation formation) {
        try {
            Method realloc = Formation.class.getDeclaredMethod("reallocation");
            realloc.setAccessible(true);
            realloc.invoke(formation);

            Method sendPacket = Formation.class.getDeclaredMethod("sendPacket");
            sendPacket.setAccessible(true);
            sendPacket.invoke(formation);
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    private long getUniqueId() {
        return lastId.incrementAndGet() + System.currentTimeMillis();
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level world, Player player, InteractionHand hand) {
        return InteractionResultHolder.pass(player.getItemInHand(hand));
    }

    /** 1.12 onItemUse */
    @Override
    public InteractionResult useOn(UseOnContext context) {
        Player player = context.getPlayer();
        Level world = context.getLevel();
        BlockPos pos = context.getClickedPos();
        ItemStack itemStack = context.getItemInHand();
        if (world.isClientSide) return InteractionResult.SUCCESS;
        if (player == null) return InteractionResult.PASS; // port: 1.20 can use items without a player (dispensers do not)

        RailMap rm0 = findRailMap(world, player, pos.getX(), pos.getY(), pos.getZ());
        if (rm0 == null) return InteractionResult.PASS;

        List<TrainSet> trainSets = getFormationFromItem(itemStack);
        if (trainSets.isEmpty()) return InteractionResult.FAIL;

        int startIndex = rm0.getNearlestPoint(SEARCH_SPLIT, pos.getX() + 0.5D, pos.getZ() + 0.5D);
        double startDist = rm0.getLength() * ((double) startIndex / SEARCH_SPLIT);

        float railYawAtStart = NGTMath.wrapAngle(rm0.getRailYaw(SEARCH_SPLIT, startIndex));
        float fixedYaw = EntityBogie.fixBogieYaw(-player.getYRot(), railYawAtStart);
        boolean isReverse = Math.abs(NGTMath.wrapAngle(fixedYaw - railYawAtStart)) > 90.0F;
        double dirMul = isReverse ? -1.0D : 1.0D;

        long formationId = getUniqueId();
        Formation formation = new Formation(formationId, trainSets.size());
        RailContext ctx = new RailContext(rm0, startDist);
        float prevYaw = fixedYaw;

        for (int i = 0; i < trainSets.size(); i++) {
            TrainSet set = trainSets.get(i);
            double offsetFromStart = set.posZ * dirMul;
            double targetDist = startDist + offsetFromStart;
            PosRotation pr = resolvePos(world, player, ctx, targetDist, prevYaw, dirMul);
            prevYaw = pr.yaw;

            spawnCar(world, this, formation, set, i, pr);
        }

        finishFormation(formation);

        if (!player.getAbilities().instabuild) itemStack.shrink(1);
        return InteractionResult.SUCCESS;
    }

    public RailMap findRailMap(Level world, Player player, int bx, int by, int bz) {
        for (int dy = 0; dy >= -2; dy--) {
            RailMap rm = TileEntityLargeRailBase.getRailMapFromCoordinates(
                    world, player, bx + 0.5D, by + dy, bz + 0.5D);
            if (rm != null) return rm;
        }
        return null;
    }

    private RailMap findNextRailMap(Level world, Player player,
                                    double cx, double cy, double cz,
                                    RailMap exclude) {
        int bx = Mth.floor(cx);
        int by = Mth.floor(cy);
        int bz = Mth.floor(cz);

        for (int dy = 1; dy >= -1; dy--) {
            for (int dx = -2; dx <= 2; dx++) {
                for (int dz = -2; dz <= 2; dz++) {
                    RailMap rm = TileEntityLargeRailBase.getRailMapFromCoordinates(
                            world, player,
                            bx + dx + 0.5D,
                            by + dy,
                            bz + dz + 0.5D);
                    if (rm != null && !rm.equals(exclude)) {
                        return rm;
                    }
                }
            }
        }
        return null;
    }

    public PosRotation resolvePos(Level world, Player player,
                                  RailContext ctx, double targetDist,
                                  float refYaw, double dirMul) {
        return traverseFromStart(world, player, ctx.railMap, ctx.baseDist,
                targetDist, refYaw, dirMul, 0);
    }

    private PosRotation traverseFromStart(Level world, Player player,
                                          RailMap startMap, double startDist,
                                          double targetDist, float refYaw,
                                          double dirMul, int depth) {
        double len = startMap.getLength();
        double localTarget = targetDist;

        if (localTarget >= 0.0D && localTarget <= len) {
            return sampleRail(startMap, localTarget, refYaw);
        }

        if (depth >= 16) {
            return extrapolate(startMap, localTarget, refYaw);
        }
        boolean forward = localTarget > len;
        int edgeIdx = forward ? POS_SPLIT : 0;
        double[] edgePosZX = startMap.getRailPos(POS_SPLIT, edgeIdx);
        double edgeX = edgePosZX[1];
        double edgeZ = edgePosZX[0];
        double edgeY = startMap.getRailHeight(POS_SPLIT, edgeIdx);

        RailMap nextMap = findNextRailMap(world, player, edgeX, edgeY, edgeZ, startMap);

        if (nextMap == null) {
            return extrapolate(startMap, localTarget, refYaw);
        }
        double overflow = forward ? (localTarget - len) : localTarget;

        int edgeIdxNext = forward ? 0 : POS_SPLIT;
        double[] nextEdgePosZX = nextMap.getRailPos(POS_SPLIT, edgeIdxNext);
        double nextEdgeX = nextEdgePosZX[1];
        double nextEdgeZ = nextEdgePosZX[0];
        double[] nextEndPosZX = nextMap.getRailPos(POS_SPLIT, forward ? POS_SPLIT : 0);
        double distToStart = dist2D(edgeX, edgeZ, nextEdgePosZX[1], nextEdgePosZX[0]);
        double distToEnd = dist2D(edgeX, edgeZ, nextEndPosZX[1], nextEndPosZX[0]);

        double nextTargetDist;
        if (distToStart <= distToEnd) {
            nextTargetDist = forward ? overflow : nextMap.getLength() + overflow;
        } else {
            nextTargetDist = forward ? nextMap.getLength() - overflow : -overflow;
        }

        return traverseFromStart(world, player, nextMap, 0.0D,
                nextTargetDist, refYaw, dirMul, depth + 1);
    }

    private double dist2D(double x0, double z0, double x1, double z1) {
        double dx = x1 - x0;
        double dz = z1 - z0;
        return Math.sqrt(dx * dx + dz * dz);
    }

    private PosRotation sampleRail(RailMap rm, double dist, float refYaw) {
        double len = rm.getLength();
        if (len <= 0.0D) {
            double[] p = rm.getRailPos(1, 0);
            return new PosRotation(refYaw, 0f, 0f, p[1], rm.getRailHeight(1, 0), p[0]);
        }
        double ratio = Mth.clamp(dist / len, 0.0D, 1.0D);
        int index = Mth.clamp((int) (ratio * POS_SPLIT), 0, POS_SPLIT);

        float railYaw = NGTMath.wrapAngle(rm.getRailYaw(POS_SPLIT, index));
        float yaw = EntityBogie.fixBogieYaw(refYaw, railYaw);
        float pitch = EntityBogie.fixBogiePitch(rm.getRailPitch(POS_SPLIT, index), railYaw, yaw);
        float roll = rm.getRailRoll(POS_SPLIT, index);

        double[] posZX = rm.getRailPos(POS_SPLIT, index);
        return new PosRotation(yaw, pitch, roll, posZX[1], rm.getRailHeight(POS_SPLIT, index), posZX[0]);
    }

    private PosRotation extrapolate(RailMap rm, double dist, float refYaw) {
        boolean forward = dist > rm.getLength();
        double clampedDist = forward ? rm.getLength() : 0.0D;
        double overflow = forward ? dist - rm.getLength() : dist;

        PosRotation edge = sampleRail(rm, clampedDist, refYaw);
        float radF = (float) Math.toRadians(edge.yaw);
        float pitchF = (float) Math.toRadians(edge.pitch);
        double cosP = Math.cos(pitchF);

        return new PosRotation(edge.yaw, edge.pitch, edge.roll,
                edge.posX + (-Math.sin(radF) * cosP * overflow),
                edge.posY + (-Math.sin(pitchF) * overflow),
                edge.posZ + (Math.cos(radF) * cosP * overflow));
    }

    public EntityTrainBase createTrainEntity(Level world, String modelName) {
        try {
            ModelSetVehicleBase<TrainConfig> modelSet =
                    (ModelSetVehicleBase<TrainConfig>) ModelPackManager.INSTANCE.getResourceSet(RTMResource.TRAIN_EC, modelName);
            if (modelSet != null && !modelSet.isDummy()) {
                String subType = modelSet.getConfig().getSubType();
                if ("DC".equalsIgnoreCase(subType)) return new EntityTrainDieselCar(world, "");
                if ("CC".equalsIgnoreCase(subType)) return new EntityFreightCar(world, "");
                if ("TC".equalsIgnoreCase(subType)) return new EntityTanker(world, "");
                if ("Test".equalsIgnoreCase(subType)) return new EntityTrainTest(world, "");
            }
        } catch (Exception ignored) {
        }
        return new EntityTrainElectricCar(world, "");
    }

    private static class RailContext {
        final RailMap railMap;
        final double baseDist;

        RailContext(RailMap rm, double base) {
            this.railMap = rm;
            this.baseDist = base;
        }
    }

    public static class TrainSet {
        public String modelName;
        public double posX, posY, posZ;
        public float yaw, pitch;
        public int index, dir;

        public TrainSet(String model, int index, double x, double y, double z,
                        float yaw, float pitch, int dir) {
            this.modelName = model;
            this.index = index;
            this.posX = x;
            this.posY = y;
            this.posZ = z;
            this.yaw = yaw;
            this.pitch = pitch;
            this.dir = dir;
        }

        public static TrainSet readFromNBT(CompoundTag nbt) {
            return new TrainSet(
                    nbt.getString("model"), nbt.getInt("index"),
                    nbt.getFloat("pos_x"), nbt.getFloat("pos_y"), nbt.getFloat("pos_z"),
                    nbt.getFloat("yaw"), nbt.getFloat("pitch"),
                    nbt.contains("dir") ? nbt.getInt("dir") : 0);
        }
    }

    private static class PosRotation {
        final float yaw, pitch, roll;
        final double posX, posY, posZ;

        PosRotation(float yaw, float pitch, float roll,
                    double posX, double posY, double posZ) {
            this.yaw = yaw;
            this.pitch = pitch;
            this.roll = roll;
            this.posX = posX;
            this.posY = posY;
            this.posZ = posZ;
        }
    }
}
