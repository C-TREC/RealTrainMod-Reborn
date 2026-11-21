package tw.com.c_trec.rtmr.forge;

import tw.com.c_trec.rtmr.ngtlib.block.LegacyLiquidFluid;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.pathfinder.BlockPathTypes;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.client.extensions.common.IClientFluidTypeExtensions;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fluids.FluidType;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegisterEvent;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

/**
 * Forge needs a FluidType for every fluid (Fluid#getFluidType; Fabric has none). One per RTM LegacyLiquidFluid,
 * registered as {@code rtm:<name>}, chosen so entities see what Fabric's tags give them:
 * <ul>
 * <li>1.12 Material.LAVA fluids (pig_iron_l, steel_l, slag; in {@code minecraft:lava}): lava's properties, lava pushing
 * (0.007 ultrawarm / 0.0023), lava item movement, and Entity#isInLava (tw.com.c_trec.rtmr.forge.mixin.EntityLavaMixin) = lava
 * damage / movement as with the lava tag on Fabric</li>
 * <li>the others (furnace_fire, exhaust_gas; in no fluid tag): no pushing, swimming, drowning, extinguishing, fall damage
 * change, path type (vanilla falls back to the block), as entities ignore them on Fabric</li>
 * </ul>
 * Client: the still / flowing sprites of RtmClientPlatform#registerFluidSprites, no tint (Fabric SimpleFluidRenderHandler).
 */
public final class ForgeFluids {
    private static final Map<Fluid, FluidType> TYPES = new ConcurrentHashMap<>();
    private static final Map<Fluid, ResourceLocation[]> SPRITES = new ConcurrentHashMap<>();

    private ForgeFluids() {
    }

    public static void register(IEventBus modBus) {
        modBus.addListener((RegisterEvent e) -> {
            if (e.getRegistryKey().equals(ForgeRegistries.Keys.FLUID_TYPES)) {
                TYPES.forEach((fluid, type) -> e.register(ForgeRegistries.Keys.FLUID_TYPES,
                        new ResourceLocation("rtm", ((LegacyLiquidFluid) fluid).getName()), () -> type));
            }
        });
    }

    /** tw.com.c_trec.rtmr.forge.mixin.LegacyLiquidFluidMixin, end of the constructor */
    public static void create(LegacyLiquidFluid fluid, String name, boolean lava) {
        TYPES.computeIfAbsent(fluid, f -> lava ? new LavaLike(name) : new Inert(name));
    }

    public static FluidType typeOf(Fluid fluid) {
        return TYPES.get(fluid);
    }

    public static boolean isLavaLike(FluidType type) {
        return type instanceof LavaLike;
    }

    public static void setSprites(Fluid fluid, ResourceLocation still, ResourceLocation flow) {
        SPRITES.put(fluid, new ResourceLocation[]{still, flow});
    }

    private static ResourceLocation sprite(FluidType type, int i) {
        for (Map.Entry<Fluid, FluidType> e : TYPES.entrySet()) {
            if (e.getValue() == type) {
                ResourceLocation[] s = SPRITES.get(e.getKey());
                return s != null ? s[i] : null;
            }
        }
        return null;
    }

    private static class Base extends FluidType {
        Base(Properties properties) {
            super(properties);
        }

        @Override
        public void initializeClient(Consumer<IClientFluidTypeExtensions> consumer) {
            FluidType self = this;
            consumer.accept(new IClientFluidTypeExtensions() {
                @Override
                public ResourceLocation getStillTexture() {
                    return sprite(self, 0);
                }

                @Override
                public ResourceLocation getFlowingTexture() {
                    return sprite(self, 1);
                }
            });
        }
    }

    /** ForgeMod.LAVA_TYPE's properties and overrides */
    private static final class LavaLike extends Base {
        LavaLike(String name) {
            super(Properties.create().descriptionId("fluid.rtm." + name).canSwim(false).canDrown(false)
                    .pathType(BlockPathTypes.LAVA).adjacentPathType(null).lightLevel(15).density(3000).viscosity(6000).temperature(1300));
        }

        @Override
        public double motionScale(Entity entity) {
            return entity.level().dimensionType().ultraWarm() ? 0.007D : 0.0023333333333333335D;
        }

        @Override
        public void setItemMovement(ItemEntity entity) {
            Vec3 v = entity.getDeltaMovement();
            entity.setDeltaMovement(v.x * 0.95F, v.y + (v.y < 0.06F ? 5.0E-4F : 0.0F), v.z * 0.95F);
        }
    }

    private static final class Inert extends Base {
        Inert(String name) {
            super(Properties.create().descriptionId("fluid.rtm." + name).canPushEntity(false).canSwim(false).canDrown(false)
                    .canExtinguish(false).canHydrate(false).supportsBoating(false).fallDistanceModifier(1.0F)
                    .pathType(null).adjacentPathType(null));
        }
    }
}
