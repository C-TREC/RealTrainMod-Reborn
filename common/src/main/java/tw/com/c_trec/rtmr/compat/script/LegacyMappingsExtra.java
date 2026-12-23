package tw.com.c_trec.rtmr.compat.script;

import jdk.dynalink.beans.StaticClass;
import jp.ngt.ngtlib.item.ItemUtil;
import tw.com.c_trec.rtmr.compat.legacy.LegacyBlockProperties;
import jp.ngt.rtm.entity.train.parts.EntityVehiclePart;
import tw.com.c_trec.rtmr.mixin.BaseCommandBlockAccessor;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.Container;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BaseCommandBlock;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.CommandBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;
import tw.com.c_trec.rtmr.mixin.BiomeAccessor;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.List;

import static tw.com.c_trec.rtmr.compat.script.LegacyMembers.field;
import static tw.com.c_trec.rtmr.compat.script.LegacyMembers.method;
import static tw.com.c_trec.rtmr.compat.script.LegacyMembers.staticMethod;

/**
 * Second tranche of legacy members, by usage in docs/pack-inventory/srg-resolved.tsv (members whose 1.20.4 name
 * differs; same-name members are found by the Mojang-name fallback). 1.7.10 and 1.12.2 semantics are kept where
 * they differ (noted per entry). Known limitation: 1.20.4 AABB is immutable, so 1.7.10 AxisAlignedBB#expand /
 * #offset (which changed the box in place and returned it) return a new box; scripts that use the return value
 * (all inventoried ones) behave the same.
 */
final class LegacyMappingsExtra {
    private LegacyMappingsExtra() {
    }

    private static int i(Object o) {
        return LegacyMembers.toInt32(o);
    }

    private static double d(Object o) {
        return LegacyMembers.toNumber(o);
    }

    static void register() {
        aabb();
        vec3();
        direction();
        blockState();
        entity();
        player();
        resourceLocation();
        tileEntity();
        world();
        nbt();
        hitResult();
        classForName();
        srgGaps();
    }

    // ------------------------------------------------------------------ SRG names the link table cannot follow

    /**
     * Members whose 1.20.1 counterpart needs conversion code, found unresolved in packs by LegacySrgLinks (Shanghai Metro
     * SHM_05C02: rain shield, light ray tracing, CCTV). Where the 1.12 MCP name is also a 1.20.1 Mojang method with
     * another result (Level#getBiome returns a Holder), only the SRG name is registered.
     */
    private static void srgGaps() {
        // 1.12 IBlockState#getMaterial: materials are gone; the shim answers isLiquid / isSolid / blocksMovement ...
        method(BlockState.class, (s, a) -> new LegacyMaterial(s), "func_185904_a", "getMaterial");
        method(Level.class, (w, a) -> w.getBiome((BlockPos) a[0]).value(), "func_180494_b");
        // 1.12 getPrecipitationHeight: the first block above the ground that blocks motion or holds fluid
        method(Level.class, (w, a) -> w.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING, (BlockPos) a[0]), "func_175725_q", "getPrecipitationHeight");
        method(LevelChunk.class, (c, a) -> c.getLevel().getBrightness((LightLayer) a[0], (BlockPos) a[1]), "func_177413_a", "getLightFor");
        // 1.12 loadedEntityList (a live list; scripts iterate it): a snapshot of the level's entities
        field(ServerLevel.class, w -> {
            List<Entity> l = new ArrayList<>();
            w.getAllEntities().forEach(l::add);
            return l;
        }, null, "field_72996_f", "loadedEntityList");
        // 1.12 Biome#getEnableSnow: the snowy biomes are the ones too cold for rain (vanilla's 0.15 threshold)
        method(Biome.class, (b, a) -> b.getBaseTemperature() < 0.15F, "func_76746_c", "getEnableSnow");
        method(Biome.class, (b, a) -> ((BiomeAccessor) (Object) b).rtm$getTemperature((BlockPos) a[0]), "func_180626_a", "getTemperature");
        method(Level.class, (w, a) -> tw.com.c_trec.rtmr.compat.script.shim.LegacyBiomeProvider.INSTANCE, "func_72959_q", "getBiomeProvider");
        // ICommandSender#sendMessage(ITextComponent): a component, or any value as its text
        method(Entity.class, (e, a) -> {
            e.sendSystemMessage(component(a[0]));
            return null;
        }, "func_145747_a", "sendMessage", "addChatMessage");
        method(MinecraftServer.class, (s, a) -> {
            s.sendSystemMessage(component(a[0]));
            return null;
        }, "func_145747_a", "sendMessage", "addChatMessage");
        // 1.7.10 isRainingAt(x, y, z) (1.20 has isRainingAt(BlockPos) under the same name)
        method(Level.class, (w, a) -> w.isRainingAt(new BlockPos(i(a[0]), i(a[1]), i(a[2]))), "func_72951_B");
        resources();
    }

    /** 1.12 IResourceManager#getAllResources / IResource#getInputStream (10010型, AR1000, BR2000: reading pack files) */
    private static void resources() {
        method(ResourceManager.class, (rm, a) -> rm.getResourceStack(a[0] instanceof ResourceLocation r ? r : new ResourceLocation(String.valueOf(a[0]))),
                "func_135056_b", "getAllResources");
        method(Resource.class, (r, a) -> {
            try {
                return r.open();
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        }, "func_110527_b", "getInputStream");
    }

    private static Component component(Object o) {
        return o instanceof Component c ? c : Component.literal(String.valueOf(o));
    }

    // ------------------------------------------------------------------ Class.forName

    /**
     * {@code java.lang.Class.forName(name[, initialize, loader])} called by a script. 1.12 Forge runs with the MCP class
     * names, so a pack can look a Minecraft class up by its 1.12 name: SuperRailBuilderX's AppleExtended path reflects
     * {@code BlockMarker#createRail(World, ...)} with {@code Class.forName("net.minecraft.world.World", false, loader)}
     * for every rail it lays (a ClassNotFoundException here made every SRBX build fail with "create_failed"). Names
     * in {@link LegacyClassAliases} resolve to their 1.20 class, as for Java.type / Packages / importPackage; every
     * other name goes to Class.forName unchanged (the same ClassNotFoundException).
     */
    private static void classForName() {
        staticMethod(Class.class, LegacyMappingsExtra::forName, "forName");
    }

    private static Object forName(Object[] a) {
        String name = String.valueOf(a.length > 0 ? a[0] : null);
        Class<?> alias = LegacyClassAliases.resolve(name);
        if (alias != null) return alias;
        try {
            if (a.length >= 3) {
                return Class.forName(name, !(a[1] instanceof Boolean b) || b, (ClassLoader) a[2]);
            }
            // the 1-argument form uses the caller's loader: the one of the game classes
            return Class.forName(name, true, LegacyMappingsExtra.class.getClassLoader());
        } catch (ClassNotFoundException e) {
            throw LegacyMappingsExtra.<RuntimeException>sneaky(e);
        }
    }

    /** rethrows a checked exception unchanged (scripts catch the same ClassNotFoundException as with the plain call) */
    @SuppressWarnings("unchecked")
    private static <T extends Throwable> T sneaky(Throwable e) throws T {
        throw (T) e;
    }

    // ------------------------------------------------------------------ AxisAlignedBB

    private static void aabb() {
        LegacyClassAliases.register("net.minecraft.util.AxisAlignedBB", () -> AABB.class);
        LegacyClassAliases.register("net.minecraft.util.math.AxisAlignedBB", () -> AABB.class);
        // 1.7.10 static AxisAlignedBB.getBoundingBox(minX, minY, minZ, maxX, maxY, maxZ)
        staticMethod(AABB.class, a -> new AABB(d(a[0]), d(a[1]), d(a[2]), d(a[3]), d(a[4]), d(a[5])), "func_72330_a", "getBoundingBox");
        field(AABB.class, b -> b.minX, null, "field_72340_a");
        field(AABB.class, b -> b.minY, null, "field_72338_b");
        field(AABB.class, b -> b.minZ, null, "field_72339_c");
        field(AABB.class, b -> b.maxX, null, "field_72336_d");
        field(AABB.class, b -> b.maxY, null, "field_72337_e");
        field(AABB.class, b -> b.maxZ, null, "field_72334_f");
        // 1.7.10 expand(x, y, z) / 1.12 grow(x, y, z) [grow(d)]: all sides
        method(AABB.class, (b, a) -> a.length == 1 ? b.inflate(d(a[0])) : b.inflate(d(a[0]), d(a[1]), d(a[2])), "func_72314_b", "grow");
        method(AABB.class, (b, a) -> b.inflate(d(a[0])), "func_186662_g");
        // 1.7.10 addCoord / 1.12 expand: towards the sign of each value (MCP "expand" follows 1.12)
        method(AABB.class, (b, a) -> b.expandTowards(d(a[0]), d(a[1]), d(a[2])), "func_72321_a", "addCoord", "expand");
        // 1.7.10 contract(x, y, z): all sides; 1.12 contract (func_191195_a) = 1.20.4 contract, shrink(d) = deflate(d)
        method(AABB.class, (b, a) -> b.deflate(d(a[0]), d(a[1]), d(a[2])), "func_72331_e");
        method(AABB.class, (b, a) -> b.contract(d(a[0]), d(a[1]), d(a[2])), "func_191195_a");
        method(AABB.class, (b, a) -> b.deflate(d(a[0])), "func_186664_h", "shrink");
        // offset(x, y, z) / offset(BlockPos) / offset(Vec3d), 1.7.10 getOffsetBoundingBox
        method(AABB.class, (b, a) -> {
            if (a.length == 1) return a[0] instanceof BlockPos p ? b.move(p) : b.move((Vec3) a[0]);
            return b.move(d(a[0]), d(a[1]), d(a[2]));
        }, "func_72317_d", "func_186670_a", "func_191194_a", "offset", "func_72325_c", "getOffsetBoundingBox");
        method(AABB.class, (b, a) -> {
            if (a.length == 6) return b.intersects(d(a[0]), d(a[1]), d(a[2]), d(a[3]), d(a[4]), d(a[5]));
            if (a.length == 2) return b.intersects((Vec3) a[0], (Vec3) a[1]);
            return b.intersects((AABB) a[0]);
        }, "func_72326_a", "func_186668_a", "func_189973_a", "intersectsWith", "intersects");
        method(AABB.class, (b, a) -> a.length == 3 ? b.contains(d(a[0]), d(a[1]), d(a[2])) : b.contains((Vec3) a[0]),
                "func_72318_a", "isVecInside", "contains");
        method(AABB.class, (b, a) -> b.minmax((AABB) a[0]), "func_111270_a", "union");
        method(AABB.class, (b, a) -> b.intersect((AABB) a[0]), "func_191500_a");
        method(AABB.class, (b, a) -> b.getSize(), "func_72320_b", "getAverageEdgeLength");
        method(AABB.class, (b, a) -> b.getCenter(), "func_189972_c");
        method(AABB.class, (b, a) -> b.hasNaN(), "func_181656_b");
        method(AABB.class, (b, a) -> b.setMaxY(d(a[0])), "func_186666_e");
        method(AABB.class, (b, a) -> b, "func_72329_c", "copy"); // immutable: the copy is the box itself
        method(AABB.class, (b, a) -> xOffset(b, (AABB) a[0], d(a[1])), "func_72316_a", "calculateXOffset");
        method(AABB.class, (b, a) -> yOffset(b, (AABB) a[0], d(a[1])), "func_72323_b", "calculateYOffset");
        method(AABB.class, (b, a) -> zOffset(b, (AABB) a[0], d(a[1])), "func_72322_c", "calculateZOffset");
    }

    /** 1.12 AxisAlignedBB#calculateXOffset */
    static double xOffset(AABB self, AABB other, double offset) {
        if (other.maxY > self.minY && other.minY < self.maxY && other.maxZ > self.minZ && other.minZ < self.maxZ) {
            if (offset > 0.0D && other.maxX <= self.minX) {
                offset = Math.min(offset, self.minX - other.maxX);
            } else if (offset < 0.0D && other.minX >= self.maxX) {
                offset = Math.max(offset, self.maxX - other.minX);
            }
        }
        return offset;
    }

    /** 1.12 AxisAlignedBB#calculateYOffset */
    static double yOffset(AABB self, AABB other, double offset) {
        if (other.maxX > self.minX && other.minX < self.maxX && other.maxZ > self.minZ && other.minZ < self.maxZ) {
            if (offset > 0.0D && other.maxY <= self.minY) {
                offset = Math.min(offset, self.minY - other.maxY);
            } else if (offset < 0.0D && other.minY >= self.maxY) {
                offset = Math.max(offset, self.maxY - other.minY);
            }
        }
        return offset;
    }

    /** 1.12 AxisAlignedBB#calculateZOffset */
    static double zOffset(AABB self, AABB other, double offset) {
        if (other.maxX > self.minX && other.minX < self.maxX && other.maxY > self.minY && other.minY < self.maxY) {
            if (offset > 0.0D && other.maxZ <= self.minZ) {
                offset = Math.min(offset, self.minZ - other.maxZ);
            } else if (offset < 0.0D && other.minZ >= self.maxZ) {
                offset = Math.max(offset, self.maxZ - other.minZ);
            }
        }
        return offset;
    }

    // ------------------------------------------------------------------ Vec3 / Vec3d

    private static void vec3() {
        LegacyClassAliases.register("net.minecraft.util.Vec3", () -> Vec3.class);
        LegacyClassAliases.register("net.minecraft.util.math.Vec3d", () -> Vec3.class);
        field(Vec3.class, v -> v.x, null, "field_72450_a", "xCoord");
        field(Vec3.class, v -> v.y, null, "field_72448_b", "yCoord");
        field(Vec3.class, v -> v.z, null, "field_72449_c", "zCoord");
        method(Vec3.class, (v, a) -> v.add(d(a[0]), d(a[1]), d(a[2])), "func_72441_c", "addVector");
        // 1.7.10 static Vec3.createVectorHelper(x, y, z)
        staticMethod(Vec3.class, a -> new Vec3(d(a[0]), d(a[1]), d(a[2])), "func_72443_a", "createVectorHelper");
    }

    // ------------------------------------------------------------------ EnumFacing, EnumDyeColor

    private static void direction() {
        LegacyClassAliases.register("net.minecraft.util.EnumFacing", () -> Direction.class);
        method(Direction.class, (f, a) -> f.get3DDataValue(), "func_176745_a", "getIndex");
        method(Direction.class, (f, a) -> f.get2DDataValue(), "func_176736_b", "getHorizontalIndex");
        method(Direction.class, (f, a) -> f.getNormal(), "func_176730_m", "getDirectionVec");
        method(Direction.class, (f, a) -> f.getOpposite(), "func_176734_d");
        method(Direction.class, (f, a) -> f.getClockWise(), "func_176746_e", "rotateY");
        method(Direction.class, (f, a) -> f.getStepX(), "func_82601_c", "getFrontOffsetX", "getXOffset");
        method(Direction.class, (f, a) -> f.getStepY(), "func_96559_d", "getFrontOffsetY", "getYOffset");
        method(Direction.class, (f, a) -> f.getStepZ(), "func_82599_e", "getFrontOffsetZ", "getZOffset");
        method(Direction.class, (f, a) -> f.getName(), "func_176610_l", "func_176742_j");
        staticMethod(Direction.class, a -> Direction.from3DDataValue(i(a[0])), "func_82600_a", "getFront");
        staticMethod(Direction.class, a -> Direction.from2DDataValue(i(a[0])), "func_176731_b", "getHorizontal");

        LegacyClassAliases.register("net.minecraft.item.EnumDyeColor", () -> DyeColor.class);
        // 1.12 EnumDyeColor: metadata = DyeColor id (white 0 .. black 15), dye damage = 15 - metadata
        method(DyeColor.class, (c, a) -> c.getId(), "func_176765_a", "getMetadata");
        method(DyeColor.class, (c, a) -> 15 - c.getId(), "func_176767_b", "getDyeDamage");
        method(DyeColor.class, (c, a) -> LegacyBlockProperties.DYE_NAMES_1122[c.getId()], "func_176610_l", "getName");
        method(DyeColor.class, (c, a) -> c == DyeColor.LIGHT_BLUE ? "lightBlue" : LegacyBlockProperties.DYE_NAMES_1122[c.getId()], "func_176762_d", "getUnlocalizedName");
        staticMethod(DyeColor.class, a -> DyeColor.byId(i(a[0]) & 15), "func_176764_b", "byMetadata");
        staticMethod(DyeColor.class, a -> DyeColor.byId(15 - (i(a[0]) & 15)), "func_176766_a", "byDyeDamage");
    }

    // ------------------------------------------------------------------ IBlockState

    private static void blockState() {
        LegacyClassAliases.register("net.minecraft.block.state.IBlockState", () -> BlockState.class);
        // 1.12 getProperties(): property -> value of the legacy (id, meta) state, sorted by property name
        method(BlockState.class, (s, a) -> LegacyBlockProperties.of(s), "func_177228_b");
    }

    // ------------------------------------------------------------------ Entity

    private static void entity() {
        LegacyClassAliases.register("net.minecraft.entity.player.EntityPlayer", () -> Player.class);
        LegacyClassAliases.register("net.minecraft.entity.EntityLivingBase", () -> net.minecraft.world.entity.LivingEntity.class);
        // 1.7.10 Entity.boundingBox (final field) / 1.12 getEntityBoundingBox()
        field(Entity.class, Entity::getBoundingBox, null, "field_70121_D", "boundingBox");
        method(Entity.class, (e, a) -> e.getBoundingBox(), "func_174813_aQ", "getEntityBoundingBox");
        // 1.12 getCollisionBoundingBox(): solid box for other entities or null = 1.20 canBeCollidedWith
        method(Entity.class, (e, a) -> e.canBeCollidedWith() ? e.getBoundingBox() : null, "func_70046_E", "getCollisionBoundingBox");
        method(Entity.class, (e, a) -> {
            e.setPos(d(a[0]), d(a[1]), d(a[2]));
            return null;
        }, "func_70107_b", "setPosition");
        method(Entity.class, (e, a) -> {
            e.absMoveTo(d(a[0]), d(a[1]), d(a[2]), (float) d(a[3]), (float) d(a[4]));
            return null;
        }, "func_70080_a", "setPositionAndRotation");
        method(Entity.class, (e, a) -> a.length == 1 ? (double) e.distanceTo((Entity) a[0]) : Math.sqrt(e.distanceToSqr(d(a[0]), d(a[1]), d(a[2]))),
                "func_70011_f", "getDistance");
        method(Entity.class, (e, a) -> e.distanceTo((Entity) a[0]), "func_70032_d", "getDistanceToEntity");
        method(Entity.class, (e, a) -> a.length == 1 ? e.distanceToSqr((Entity) a[0]) : e.distanceToSqr(d(a[0]), d(a[1]), d(a[2])),
                "func_70092_e", "getDistanceSq");
        // 1.12 getDistanceSq(Entity) / 1.7.10 getDistanceSqToEntity (CR400AF-2001 JS: control button picking range)
        method(Entity.class, (e, a) -> e.distanceToSqr((Entity) a[0]), "func_70068_e", "getDistanceSqToEntity");
        method(Entity.class, (e, a) -> e.getUUID(), "func_110124_au", "getUniqueID");
        method(Entity.class, (e, a) -> e.isPassenger(), "func_70115_ae", "isRiding");
        method(Entity.class, (e, a) -> e.isVehicle(), "func_184207_aI", "isBeingRidden");
        method(Entity.class, (e, a) -> e.getLookAngle(), "func_70040_Z", "getLookVec");
        method(Entity.class, (e, a) -> e.getViewVector((float) d(a[0])), "func_70676_i", "getLook");
        method(Entity.class, (e, a) -> e.getEyePosition((float) d(a[0])), "func_174824_e", "getPositionEyes");
        method(Entity.class, (e, a) -> {
            e.stopRiding();
            return null;
        }, "func_184210_p", "dismountRidingEntity");
        // 1.7.10 mountEntity(e): null or the current mount = get off
        method(Entity.class, (e, a) -> {
            Entity m = (Entity) a[0];
            if (m == null || m == e.getVehicle()) e.stopRiding();
            else e.startRiding(m, true);
            return null;
        }, "func_70078_a", "mountEntity");
        field(Entity.class, e -> e.xOld, (e, v) -> e.xOld = d(v), "field_70142_S", "lastTickPosX");
        field(Entity.class, e -> e.yOld, (e, v) -> e.yOld = d(v), "field_70137_T", "lastTickPosY");
        field(Entity.class, e -> e.zOld, (e, v) -> e.zOld = d(v), "field_70136_U", "lastTickPosZ");
        field(Entity.class, e -> e.horizontalCollision, null, "field_70123_F", "isCollidedHorizontally", "collidedHorizontally");
        // 1.7.10 getBrightnessForRender(partialTicks) / 1.12 getBrightnessForRender(); EntityFloor uses its vehicle's (1.12)
        method(Entity.class, (e, a) -> brightnessForRender(e, a.length > 0), "func_70070_b", "getBrightnessForRender");
        // 1.7.10 getBrightness(partialTicks) / 1.12 getBrightness(): the light there as 0..1 (e.g. TKK9000's render script)
        method(Entity.class, (e, a) -> brightness(e, a.length > 0), "func_70013_c", "getBrightness");
        // 1.7.10 / 1.12 World#getSunBrightness(partialTicks) (e.g. TKK9000's render script)
        method(Level.class, (w, a) -> sunBrightness(w, a.length > 0 ? (float) d(a[0]) : 1.0F), "func_72971_b", "getSunBrightness");
    }

    /**
     * 1.12 World#getSunBrightness (= 1.20 ClientLevel#getSkyDarken, written out for both sides): the sky's light from
     * the time of day, less rain and thunder, 0.2 .. 1
     */
    static float sunBrightness(Level w, float partial) {
        float f = w.getTimeOfDay(partial);
        float g = 1.0F - (net.minecraft.util.Mth.cos(f * ((float) Math.PI * 2.0F)) * 2.0F + 0.2F);
        g = 1.0F - net.minecraft.util.Mth.clamp(g, 0.0F, 1.0F);
        g *= 1.0F - w.getRainLevel(partial) * 5.0F / 16.0F;
        g *= 1.0F - w.getThunderLevel(partial) * 5.0F / 16.0F;
        return g * 0.8F + 0.2F;
    }

    /**
     * 1.12 Entity#getBrightness: World#getLightBrightness(eye position) = the dimension's brightness table at the light
     * level there (sky light less the night's darkening, or block light, whichever is more); 1.7.10 used the point at
     * 0.66 of the bounding box height. 0 when the position is not loaded.
     */
    static float brightness(Entity e, boolean k) {
        if (e instanceof jp.ngt.rtm.entity.train.parts.EntityFloor f && f.getParentVehicle() != null) e = f.getParentVehicle();
        Level w = e.level();
        double y = k ? e.getY() + (e.getBoundingBox().maxY - e.getBoundingBox().minY) * 0.66D : e.getY() + e.getEyeHeight();
        BlockPos pos = BlockPos.containing(e.getX(), y, e.getZ());
        if (!w.isLoaded(pos)) return 0.0F;
        // LightTexture#getBrightness written out (that class is the client's; server scripts may ask too)
        float f = w.getMaxLocalRawBrightness(pos) / 15.0F;
        return net.minecraft.util.Mth.lerp(w.dimensionType().ambientLight(), f / (4.0F - 3.0F * f), 1.0F);
    }

    /**
     * 1.12 Entity#getBrightnessForRender: World#getCombinedLight(eye position, 0) = sky << 20 | block << 4;
     * 1.7.10 used the point at 0.66 of the bounding box height. 0 when the position is not loaded.
     */
    static int brightnessForRender(Entity e, boolean k) {
        if (e instanceof jp.ngt.rtm.entity.train.parts.EntityFloor f && f.getParentVehicle() != null) e = f.getParentVehicle();
        Level w = e.level();
        double y = k ? e.getY() + (e.getBoundingBox().maxY - e.getBoundingBox().minY) * 0.66D : e.getY() + e.getEyeHeight();
        BlockPos pos = BlockPos.containing(e.getX(), y, e.getZ());
        if (!w.isLoaded(pos)) return 0;
        return w.getBrightness(LightLayer.SKY, pos) << 20 | w.getBrightness(LightLayer.BLOCK, pos) << 4;
    }

    // ------------------------------------------------------------------ player, inventory, item stack

    private static void resourceLocation() {
        // 1.7.10 / 1.12 net.minecraft.util.ResourceLocation: the 1.12 constructor lower-cased and did not validate, as
        // ResourceLocationCustom does (pack textures / sounds by raw name, mapped with PackPaths where Minecraft looks them up)
        LegacyClassAliases.register("net.minecraft.util.ResourceLocation", () -> jp.ngt.ngtlib.io.ResourceLocationCustom.class);
        method(net.minecraft.resources.ResourceLocation.class, (r, a) -> r instanceof jp.ngt.ngtlib.io.ResourceLocationCustom c ? c.getResourcePath() : r.getPath(),
                "func_110623_a", "getResourcePath");
        method(net.minecraft.resources.ResourceLocation.class, (r, a) -> r instanceof jp.ngt.ngtlib.io.ResourceLocationCustom c ? c.getResourceDomain() : r.getNamespace(),
                "func_110624_b", "getResourceDomain");
    }

    private static void player() {
        LegacyClassAliases.register("net.minecraft.item.ItemStack", () -> ItemStack.class);
        LegacyClassAliases.register("net.minecraft.item.Item", () -> net.minecraft.world.item.Item.class);
        field(Player.class, Player::getInventory, null, "field_71071_by", "inventory");
        method(Inventory.class, (inv, a) -> inv.getSelected(), "func_70448_g", "getCurrentItem");
        field(Inventory.class, inv -> inv.selected, (inv, v) -> inv.selected = i(v), "field_70461_c", "currentItem");
        // 1.12 NonNullList (1.7.10 ItemStack[]; scripts index it on the 1.7.10 branch only)
        field(Inventory.class, inv -> inv.items, null, "field_70462_a", "mainInventory");
        method(Container.class, (c, a) -> c.getItem(i(a[0])), "func_70301_a", "getStackInSlot");
        method(Container.class, (c, a) -> c.getContainerSize(), "func_70302_i_", "getSizeInventory");
        method(Container.class, (c, a) -> {
            c.setChanged();
            return null;
        }, "func_70296_d", "markDirty");

        // 1.12 / 1.7.10 getItem (item flattening): a flattened kind is its family representative
        // (the RTMItem / RTMBlock item object, meta 0 kind), so 1.12 checks such as getItem() == RTMItem.installedObject
        // or ignore lists of RTMItem fields hold for every kind; getItemDamage below gives the kind's 1.12 meta
        method(ItemStack.class, (s, a) -> tw.com.c_trec.rtmr.item.flattening.ItemFlattening.scriptItem(s.getItem()), "func_77973_b", "getItem");
        // 1.12 getMetadata / getItemDamage (RTM items keep their 1.12 metadata, see ItemUtil; a flattened kind its meta)
        method(ItemStack.class, (s, a) -> ItemUtil.getMetadata(s), "func_77960_j", "func_77952_i", "getMetadata", "getItemDamage");
        method(ItemStack.class, (s, a) -> s.hasTag(), "func_77942_o", "hasTagCompound");
        method(ItemStack.class, (s, a) -> {
            s.setTag((CompoundTag) a[0]);
            return null;
        }, "func_77982_d", "setTagCompound");
        field(ItemStack.class, ItemStack::getCount, (s, v) -> s.setCount(i(v)), "field_77994_a", "stackSize");
        staticMethod(net.minecraft.world.item.Item.class, a -> asItem(a[0]), "func_150898_a", "getItemFromBlock");
        staticMethod(net.minecraft.world.level.block.Block.class, a -> tw.com.c_trec.rtmr.compat.legacy.LegacyBlocks.legacyBlockOrModern(
                net.minecraft.world.level.block.Block.byItem((net.minecraft.world.item.Item) a[0]).defaultBlockState()), "func_149634_a", "getBlockFromItem");
    }

    private static Object asItem(Object block) {
        if (block instanceof tw.com.c_trec.rtmr.compat.legacy.LegacyBlocks.LegacyBlock lb) return lb.getBlock().asItem();
        return ((net.minecraft.world.level.block.Block) block).asItem();
    }

    // ------------------------------------------------------------------ tile entities, command blocks

    private static void tileEntity() {
        LegacyClassAliases.register("net.minecraft.tileentity.TileEntityCommandBlock", () -> CommandBlockEntity.class);
        LegacyClassAliases.register("net.minecraft.tileentity.CommandBlockBaseLogic", () -> BaseCommandBlock.class);
        LegacyClassAliases.register("net.minecraft.command.server.CommandBlockLogic", () -> BaseCommandBlock.class);
        method(BlockEntity.class, (te, a) -> {
            te.setChanged();
            return null;
        }, "func_70296_d", "markDirty");
        // writeToNBT(tag): 1.7.10 void, 1.12 returns the tag; id + x/y/z + data, like 1.12
        method(BlockEntity.class, (te, a) -> {
            CompoundTag t = (CompoundTag) a[0];
            t.merge(te.saveWithFullMetadata());
            return t;
        }, "func_145841_b", "func_189515_b", "writeToNBT");
        method(BlockEntity.class, (te, a) -> {
            te.load((CompoundTag) a[0]);
            return null;
        }, "func_145839_a", "readFromNBT");
        // Forge 1.12 TileEntity#getTileData (no SRG name: a Forge method): the block entity's own persistent compound,
        // saved / synced with it as "ForgeData" (SuperRailBuilderX roadbed ownership on rail cores / bases)
        method(BlockEntity.class, (te, a) -> tw.com.c_trec.rtmr.compat.legacy.ForgeTileData.get(te), "getTileData");
        method(CommandBlockEntity.class, (te, a) -> te.getCommandBlock(), "func_145993_a", "getCommandBlockLogic");
        method(BaseCommandBlock.class, (c, a) -> c.getCommand(), "func_145753_i");
        method(BaseCommandBlock.class, (c, a) -> {
            c.setCommand(String.valueOf(a[0]));
            return null;
        }, "func_145752_a");
        // the field: only the command (setCommand also resets the success count)
        field(BaseCommandBlock.class, BaseCommandBlock::getCommand, (c, v) -> ((BaseCommandBlockAccessor) c).rtm$setCommandField(String.valueOf(v)),
                "field_145763_e", "commandStored");
    }

    // ------------------------------------------------------------------ World

    @SuppressWarnings("unchecked")
    private static void world() {
        // getEntitiesWithinAABB(Class, AABB): both versions skip spectators like 1.20.4 getEntitiesOfClass
        method(Level.class, (w, a) -> w.getEntitiesOfClass((Class<Entity>) classOf(a[0]), (AABB) a[1]), "func_72872_a", "getEntitiesWithinAABB");
        method(Level.class, (w, a) -> w.getEntities((Entity) a[0], (AABB) a[1]), "func_72839_b", "getEntitiesWithinAABBExcludingEntity");
        // 1.7.10 markBlockForUpdate(x, y, z): resend the block to clients
        method(Level.class, (w, a) -> {
            BlockPos p = new BlockPos(i(a[0]), i(a[1]), i(a[2]));
            BlockState s = w.getBlockState(p);
            w.sendBlockUpdated(p, s, s, 3);
            return null;
        }, "func_147471_g", "markBlockForUpdate");
        method(Level.class, (w, a) -> {
            w.sendBlockUpdated((BlockPos) a[0], (BlockState) a[1], (BlockState) a[2], i(a[3]));
            return null;
        }, "func_184138_a", "notifyBlockUpdate");
        field(Level.class, w -> w.isClientSide, null, "field_72995_K", "isRemote");
        field(Level.class, Level::players, null, "field_73010_i", "playerEntities");
        // 1.12 isBlockLoaded / 1.7.10 blockExists: the chunk is loaded. Not Level#isLoaded: on a server it is already
        // true while the chunk is still loading, and a script reading the block then made the server thread wait for it
        method(Level.class, (w, a) -> blockLoaded(w, (BlockPos) a[0]), "func_175667_e", "isBlockLoaded");
        method(Level.class, (w, a) -> blockLoaded(w, new BlockPos(i(a[0]), i(a[1]), i(a[2]))), "func_72899_e", "blockExists");
        method(Level.class, (w, a) -> w.isEmptyBlock((BlockPos) a[0]), "func_175623_d");
        // EnumSkyBlock (1.7.10 Sky / Block, 1.12 SKY / BLOCK) = LightLayer: getLightFor(type, pos) / getSavedLightValue(type, x, y, z)
        LegacyClassAliases.register("net.minecraft.world.EnumSkyBlock", () -> LightLayer.class);
        LegacyMembers.staticField(LightLayer.class, () -> LightLayer.SKY, "Sky");
        LegacyMembers.staticField(LightLayer.class, () -> LightLayer.BLOCK, "Block");
        method(Level.class, (w, a) -> w.getBrightness((LightLayer) a[0], (BlockPos) a[1]), "func_175642_b", "getLightFor");
        method(Level.class, (w, a) -> w.getBrightness((LightLayer) a[0], new BlockPos(i(a[1]), i(a[2]), i(a[3]))), "func_72972_b", "getSavedLightValue");
        method(Level.class, (w, a) -> w.addFreshEntity((Entity) a[0]), "func_72838_d", "spawnEntity", "spawnEntityInWorld");
        method(Level.class, (w, a) -> w.getRainLevel((float) d(a[0])), "func_72867_j", "getRainStrength");
        method(Level.class, (w, a) -> {
            w.removeBlockEntity(new BlockPos(i(a[0]), i(a[1]), i(a[2])));
            return null;
        }, "func_147475_p", "removeTileEntity");
    }

    private static Class<?> classOf(Object o) {
        return o instanceof StaticClass sc ? sc.getRepresentedClass() : (Class<?>) o;
    }

    // ------------------------------------------------------------------ NBTTagCompound

    private static void nbt() {
        method(CompoundTag.class, (t, a) -> t.getString(String.valueOf(a[0])), "func_74779_i");
        method(CompoundTag.class, (t, a) -> t.getInt(String.valueOf(a[0])), "func_74762_e", "getInteger");
        method(CompoundTag.class, (t, a) -> {
            t.putInt(String.valueOf(a[0]), i(a[1]));
            return null;
        }, "func_74768_a", "setInteger");
        method(CompoundTag.class, (t, a) -> t.getFloat(String.valueOf(a[0])), "func_74760_g");
        method(CompoundTag.class, (t, a) -> {
            t.putFloat(String.valueOf(a[0]), (float) d(a[1]));
            return null;
        }, "func_74776_a", "setFloat");
        method(CompoundTag.class, (t, a) -> {
            t.putString(String.valueOf(a[0]), String.valueOf(a[1]));
            return null;
        }, "func_74778_a", "setString");
        method(CompoundTag.class, (t, a) -> {
            t.putByte(String.valueOf(a[0]), (byte) i(a[1]));
            return null;
        }, "func_74774_a", "setByte");
        method(CompoundTag.class, (t, a) -> t.getCompound(String.valueOf(a[0])), "func_74775_l", "getCompoundTag");
        method(CompoundTag.class, (t, a) -> {
            t.put(String.valueOf(a[0]), (Tag) a[1]);
            return null;
        }, "func_74782_a", "setTag");
        method(CompoundTag.class, (t, a) -> {
            t.remove(String.valueOf(a[0]));
            return null;
        }, "func_82580_o", "removeTag");
        method(Tag.class, (t, a) -> t.copy(), "func_74737_b");
    }

    // ------------------------------------------------------------------ MovingObjectPosition / RayTraceResult

    private static void hitResult() {
        field(HitResult.class, HitResult::getLocation, null, "field_72307_f", "hitVec");
        // 1.7.10 blockX/Y/Z and int sideHit (EnumFacing index order = 1.20 3D data value); not a block hit: 0 / -1
        field(HitResult.class, r -> r instanceof BlockHitResult b ? b.getBlockPos().getX() : 0, null, "field_72311_b", "blockX");
        field(HitResult.class, r -> r instanceof BlockHitResult b ? b.getBlockPos().getY() : 0, null, "field_72312_c", "blockY");
        field(HitResult.class, r -> r instanceof BlockHitResult b ? b.getBlockPos().getZ() : 0, null, "field_72309_d", "blockZ");
        field(HitResult.class, r -> r instanceof BlockHitResult b ? b.getDirection().get3DDataValue() : -1, null, "field_72310_e");
        // 1.12 sideHit (EnumFacing) / getBlockPos(); null for entity hits
        field(HitResult.class, r -> r instanceof BlockHitResult b ? b.getDirection() : null, null, "field_178784_b", "sideHit");
        method(HitResult.class, (r, a) -> r instanceof BlockHitResult b ? b.getBlockPos() : null, "func_178782_a");
    }

    private static boolean blockLoaded(Level w, BlockPos pos) {
        return w.isInWorldBounds(pos) && w.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4) != null;
    }
}
