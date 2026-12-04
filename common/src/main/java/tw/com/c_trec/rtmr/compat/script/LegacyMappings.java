package tw.com.c_trec.rtmr.compat.script;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Vec3i;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.Blocks;

import static tw.com.c_trec.rtmr.compat.script.LegacyMembers.field;
import static tw.com.c_trec.rtmr.compat.script.LegacyMembers.method;
import static tw.com.c_trec.rtmr.compat.script.LegacyMembers.staticField;

/**
 * Legacy member names used by add-on pack scripts, by usage count in docs/pack-inventory/srg-resolved.tsv.
 * Each entry lists SRG name(s) first, then MCP name(s). Grow this from the inventory; keep 1.7.10 and 1.12.2
 * semantics (e.g. 1.7.10 TileEntity.xCoord is an int field).
 */
public final class LegacyMappings {
    private static boolean done;

    private LegacyMappings() {
    }

    public static synchronized void init() {
        if (done) return;
        done = true;
        tileEntity();
        blockPos();
        entity();
        world();
        aliases();
        blocks();
        LegacyMappingsExtra.register();
        tw.com.c_trec.rtmr.compat.script.LegacyMappingsReborn.register();
    }

    private static int i(Object o) {
        return LegacyMembers.toInt32(o);
    }

    private static float f(Object o) {
        return (float) LegacyMembers.toNumber(o);
    }

    private static void tileEntity() {
        // 1.7.10 TileEntity.xCoord/yCoord/zCoord
        field(BlockEntity.class, te -> te.getBlockPos().getX(), null, "field_145851_c", "xCoord");
        field(BlockEntity.class, te -> te.getBlockPos().getY(), null, "field_145848_d", "yCoord");
        field(BlockEntity.class, te -> te.getBlockPos().getZ(), null, "field_145849_e", "zCoord");
        // 1.12.2 TileEntity.getPos() / 1.7.10 & 1.12.2 getWorld()
        method(BlockEntity.class, (te, a) -> te.getBlockPos(), "func_174877_v", "getPos");
        method(BlockEntity.class, (te, a) -> te.getLevel(), "func_145831_w", "getWorld", "getWorldObj");
        field(BlockEntity.class, BlockEntity::getLevel, null, "field_145850_b", "worldObj", "world");
    }

    private static void blockPos() {
        method(Vec3i.class, (p, a) -> p.getX(), "func_177958_n", "getX");
        method(Vec3i.class, (p, a) -> p.getY(), "func_177956_o", "getY");
        method(Vec3i.class, (p, a) -> p.getZ(), "func_177952_p", "getZ");
        method(BlockPos.class, (p, a) -> p.offset(i(a[0]), i(a[1]), i(a[2])), "func_177982_a", "add");
    }

    private static void entity() {
        field(Entity.class, Entity::getX, (e, v) -> e.setPos(LegacyMembers.toNumber(v), e.getY(), e.getZ()), "field_70165_t", "posX");
        field(Entity.class, Entity::getY, (e, v) -> e.setPos(e.getX(), LegacyMembers.toNumber(v), e.getZ()), "field_70163_u", "posY");
        field(Entity.class, Entity::getZ, (e, v) -> e.setPos(e.getX(), e.getY(), LegacyMembers.toNumber(v)), "field_70161_v", "posZ");
        field(Entity.class, e -> e.xo, (e, v) -> e.xo = LegacyMembers.toNumber(v), "field_70169_q", "prevPosX");
        field(Entity.class, e -> e.yo, (e, v) -> e.yo = LegacyMembers.toNumber(v), "field_70167_r", "prevPosY");
        field(Entity.class, e -> e.zo, (e, v) -> e.zo = LegacyMembers.toNumber(v), "field_70166_s", "prevPosZ");
        field(Entity.class, Entity::getYRot, (e, v) -> e.setYRot(f(v)), "field_70177_z", "rotationYaw");
        field(Entity.class, Entity::getXRot, (e, v) -> e.setXRot(f(v)), "field_70125_A", "rotationPitch");
        field(Entity.class, e -> e.yRotO, (e, v) -> e.yRotO = f(v), "field_70126_B", "prevRotationYaw");
        field(Entity.class, e -> e.xRotO, (e, v) -> e.xRotO = f(v), "field_70127_C", "prevRotationPitch");
        field(Entity.class, Entity::level, null, "field_70170_p", "worldObj", "world");
        method(Entity.class, (e, a) -> e.getId(), "func_145782_y", "getEntityId");
        // 1.7.10 riddenByEntity / ridingEntity (single passenger semantics)
        field(Entity.class, e -> e.getPassengers().isEmpty() ? null : e.getPassengers().get(0), null, "field_70153_n", "riddenByEntity");
        field(Entity.class, Entity::getVehicle, null, "field_70154_o", "ridingEntity");
        // 1.12.2 Entity members used by vehicle scripts
        method(Entity.class, (e, a) -> e.getVehicle(), "func_184187_bx", "getRidingEntity");
        field(Entity.class, Entity::getVehicle, null, "field_184239_as");
        method(Entity.class, (e, a) -> e.getPassengers(), "func_184188_bt", "getPassengers");
        // 1.12 Entity#setDead (RTM entities: their 1.12 setDead through discard)
        method(Entity.class, (e, a) -> {
            e.discard();
            return null;
        }, "func_70106_y", "setDead");
        // 1.12 Entity#getName returned a String (RTM vehicles: the ResourceState name)
        method(Entity.class, (e, a) -> e.getName().getString(), "func_70005_c_", "getName");
        field(Entity.class, Entity::isRemoved, null, "field_70128_L", "isDead");
        field(Entity.class, e -> e.tickCount, (e, v) -> e.tickCount = LegacyMembers.toInt32(v), "field_70173_aa", "ticksExisted");
        field(Entity.class, e -> e.getDeltaMovement().x, (e, v) -> e.setDeltaMovement(LegacyMembers.toNumber(v), e.getDeltaMovement().y, e.getDeltaMovement().z), "field_70159_w", "motionX");
        field(Entity.class, e -> e.getDeltaMovement().y, (e, v) -> e.setDeltaMovement(e.getDeltaMovement().x, LegacyMembers.toNumber(v), e.getDeltaMovement().z), "field_70181_x", "motionY");
        field(Entity.class, e -> e.getDeltaMovement().z, (e, v) -> e.setDeltaMovement(e.getDeltaMovement().x, e.getDeltaMovement().y, LegacyMembers.toNumber(v)), "field_70179_y", "motionZ");
        // RTM EntityVehiclePart#getVehicle (renamed getParentVehicle: 1.20 Entity#getVehicle is the ridden entity)
        method(jp.ngt.rtm.entity.train.parts.EntityVehiclePart.class, (e, a) -> e.getParentVehicle(), "getVehicle");
    }

    private static void aliases() {
        LegacyClassAliases.register("org.lwjgl.opengl.GL11", () -> tw.com.c_trec.rtmr.ngtlib.renderer.compat.GL11.class);
        // LWJGL3's own GL13 has no glMultiTexCoord* in the core profile: calling it aborted the JVM (SuperRailBuilderX GUI)
        LegacyClassAliases.register("org.lwjgl.opengl.GL13", () -> tw.com.c_trec.rtmr.ngtlib.renderer.compat.GL13.class);
        // GL15 buffer objects as CPU-side stores for the emulated client arrays (CR400AF-2001 JS 26.11.14)
        LegacyClassAliases.register("org.lwjgl.opengl.GL15", () -> tw.com.c_trec.rtmr.ngtlib.renderer.compat.GL15.class);
        // Groovy source compiled by a script resolves these same aliases (LWJGL2 GL -> the legacy GL layer)
        LegacyClassAliases.register("groovy.lang.GroovyClassLoader", () -> LegacyGroovyClassLoader.class);
        LegacyClassAliases.register("org.lwjgl.util.vector.Vector3f", () -> tw.com.c_trec.rtmr.ngtlib.renderer.compat.Vector3f.class);
        LegacyClassAliases.register("org.lwjgl.input.Mouse", () -> tw.com.c_trec.rtmr.ngtlib.renderer.compat.Mouse.class);
        LegacyClassAliases.register("org.lwjgl.input.Keyboard", () -> tw.com.c_trec.rtmr.ngtlib.renderer.compat.Keyboard.class);
        LegacyClassAliases.register("net.minecraft.init.Blocks", () -> Blocks.class);
        LegacyClassAliases.register("net.minecraft.block.Block", () -> net.minecraft.world.level.block.Block.class);
        LegacyClassAliases.register("net.minecraft.util.math.MathHelper", () -> net.minecraft.util.Mth.class);
        LegacyClassAliases.register("net.minecraft.util.MathHelper", () -> net.minecraft.util.Mth.class);
        LegacyClassAliases.register("net.minecraft.nbt.NBTTagCompound", () -> net.minecraft.nbt.CompoundTag.class);
        LegacyClassAliases.register("net.minecraft.util.math.BlockPos", () -> BlockPos.class);
        LegacyClassAliases.register("net.minecraft.entity.Entity", () -> Entity.class);
        LegacyClassAliases.register("net.minecraft.tileentity.TileEntity", () -> BlockEntity.class);
        LegacyClassAliases.register("net.minecraft.world.World", () -> Level.class);
        // KaizPatchX behavior (user decision 2026-11-11): Forge Loader shim (1.12 and 1.7.10 names).
        // ATSAssistMod is intentionally not provided (user instruction 2026-11-11): packs that need it behave as on
        // a 1.7.10 server without ATSAssistMod.
        LegacyClassAliases.register("net.minecraftforge.fml.common.Loader", () -> tw.com.c_trec.rtmr.compat.script.shim.LegacyForgeLoader.class);
        LegacyClassAliases.register("cpw.mods.fml.common.Loader", () -> tw.com.c_trec.rtmr.compat.script.shim.LegacyForgeLoader.class);
        // AppleExtended 1.12 (mod id applelib) keeps its section rail in jp.apple.rail; SuperRailBuilderX's AppleExtended
        // target uses those names (the port has them in jp.apple.appleextended.rail)
        LegacyClassAliases.register("jp.apple.rail.TileEntityLargeRailSectionCore", () -> jp.apple.appleextended.rail.TileEntityLargeRailSectionCore.class);
        LegacyClassAliases.register("jp.apple.rail.util.RailChunkSectioner", () -> jp.apple.appleextended.rail.util.RailChunkSectioner.class);
        LegacyClassAliases.register("jp.apple.rail.util.RailMapSection", () -> jp.apple.appleextended.rail.util.RailMapSection.class);
        LegacyClassAliases.register("jp.apple.rail.util.RailSection", () -> jp.apple.appleextended.rail.util.RailSection.class);
    }

    private static void blocks() {
        LegacyBlockMappings.register();
    }

    private static void world() {
        method(Level.class, (w, a) -> w.isRaining(), "func_72896_J", "isRaining");
        method(Level.class, (w, a) -> w.isThundering(), "func_72911_I", "isThundering");
        method(Level.class, (w, a) -> w.getDayTime(), "func_72820_D", "getWorldTime");
        method(Level.class, (w, a) -> w.getGameTime(), "func_82737_E", "getTotalWorldTime");
        method(Level.class, (w, a) -> w.getEntity(i(a[0])), "func_73045_a", "getEntityByID");
        method(Level.class, (w, a) -> a.length == 1 ? w.getBlockEntity((BlockPos) a[0]) : w.getBlockEntity(new BlockPos(i(a[0]), i(a[1]), i(a[2]))),
                "func_147438_o", "func_175625_s", "getTileEntity");
        method(Level.class, (w, a) -> w.getBlockState((BlockPos) a[0]), "func_180495_p", "getBlockState");
    }
}
