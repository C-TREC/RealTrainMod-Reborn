package tw.com.c_trec.rtmr.compat.world.convert;

import com.mojang.serialization.MapCodec;
import jp.ngt.ngtlib.util.NGTRegHandler;
import jp.ngt.rtm.RTMCore;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import tw.com.c_trec.rtmr.ngtlib.block.IFluidBarrier;

/**
 * Inert stand-ins for old-world content that has no 1.20.4 equivalent. Other mods' blocks: {@link #OTHER_BLOCK} /
 * {@link #OTHER_AIR} without block entity, data in {@link LegacyPlaceholderStore}. RTM content (KaizPatchX slope rails, markerStraight /
 * markerVoid, deprecated blocks, Forge fluids, entities that are not ported yet). They do nothing but keep the original
 * data (legacy registry name, metadata, tile entity / entity NBT, source version) so that a later converter can restore
 * it; see {@link LegacyConverter#PLACEHOLDER_KEY}. The block is small, has no collision and shows a barrier icon; right
 * clicking it prints what it stands for. The entity is invisible and does not move.
 */
public final class LegacyPlaceholders {
    public static BlockLegacyPlaceholder BLOCK;
    public static BlockEntityType<TileEntityLegacyPlaceholder> BLOCK_ENTITY;
    public static EntityType<EntityLegacyPlaceholder> ENTITY;
    public static net.minecraft.world.item.Item ITEM;
    /** another mod's block without a 1.20.4 equivalent: solid, marked; the original data is in {@link LegacyPlaceholderStore} */
    public static BlockOtherModPlaceholder OTHER_BLOCK;
    /** a numeric block id the old world's table no longer named (air in the old game): invisible, replaceable */
    public static BlockOtherModPlaceholder OTHER_AIR;

    private LegacyPlaceholders() {
    }

    public static void init() {
        OTHER_BLOCK = tw.com.c_trec.rtmr.platform.RtmRegistry.register(net.minecraft.core.registries.Registries.BLOCK, new ResourceLocation(RTMCore.MODID, "legacy_block"),
                new BlockOtherModPlaceholder(BlockBehaviour.Properties.of().strength(1.5F, 6.0F).sound(SoundType.STONE).noLootTable(), false));
        OTHER_AIR = tw.com.c_trec.rtmr.platform.RtmRegistry.register(net.minecraft.core.registries.Registries.BLOCK, new ResourceLocation(RTMCore.MODID, "legacy_air"),
                new BlockOtherModPlaceholder(BlockBehaviour.Properties.of().noCollission().noOcclusion().replaceable().noLootTable(), true));
        BLOCK = tw.com.c_trec.rtmr.platform.RtmRegistry.register(net.minecraft.core.registries.Registries.BLOCK, new ResourceLocation(RTMCore.MODID, "legacy_placeholder"), new BlockLegacyPlaceholder());
        BLOCK_ENTITY = NGTRegHandler.registerTileEntity(TileEntityLegacyPlaceholder.class, TileEntityLegacyPlaceholder::new,
                "legacy_placeholder", RTMCore.MODID, BLOCK);
        ENTITY = tw.com.c_trec.rtmr.platform.RtmRegistry.register(net.minecraft.core.registries.Registries.ENTITY_TYPE, new ResourceLocation(RTMCore.MODID, "legacy_placeholder"),
                tw.com.c_trec.rtmr.platform.RtmPlatform.<EntityLegacyPlaceholder>entityType(EntityLegacyPlaceholder::new,
                        net.minecraft.world.entity.EntityDimensions.fixed(0.5F, 0.5F), 64, Integer.MAX_VALUE, null, false));
        // items without a 1.20.4 equivalent: tag Legacy = {Name, Meta, Source, Tag}
        ITEM = tw.com.c_trec.rtmr.platform.RtmRegistry.register(net.minecraft.core.registries.Registries.ITEM, new ResourceLocation(RTMCore.MODID, "legacy_placeholder"),
                new ItemLegacyPlaceholder(new net.minecraft.world.item.Item.Properties()));
    }

    static String describe(CompoundTag legacy) {
        return legacy.getString(LegacyConverter.PLACEHOLDER_KEY_NAME) + (legacy.contains("Meta") ? ":" + legacy.getInt("Meta") : "")
                + " (" + legacy.getString("Source") + ")";
    }

    public static final class BlockLegacyPlaceholder extends BaseEntityBlock implements IFluidBarrier {
        private static final VoxelShape SHAPE = BaseEntityBlock.box(4.0D, 4.0D, 4.0D, 12.0D, 12.0D, 12.0D);

        BlockLegacyPlaceholder() {
            super(BlockBehaviour.Properties.of().strength(1.0F, 5.0F).noCollission().noOcclusion().sound(SoundType.STONE));
        }

        /** the original data it keeps would be lost with it */
        @Override
        public boolean stopsFluids() {
            return true;
        }

        /** a bucket or dispenser asks this before it pours a fluid here */
        @Override
        public boolean canBeReplaced(BlockState state, Fluid fluid) {
            return !this.stopsFluids() && super.canBeReplaced(state, fluid);
        }

        @Override
        public RenderShape getRenderShape(BlockState state) {
            return RenderShape.MODEL;
        }

        @Override
        public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
            return SHAPE;
        }

        @Override
        public VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
            return Shapes.empty();
        }

        @Override
        public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
            return new TileEntityLegacyPlaceholder(pos, state);
        }

        @Override
        public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
            if (!level.isClientSide && level.getBlockEntity(pos) instanceof TileEntityLegacyPlaceholder te) {
                player.sendSystemMessage(Component.literal("[RTM] legacy placeholder: " + describe(te.legacy)));
            }
            return InteractionResult.sidedSuccess(level.isClientSide);
        }
    }

    /** keeps {@code Legacy} = {Name, Meta, Source, TileEntity?} */
    public static final class TileEntityLegacyPlaceholder extends BlockEntity {
        CompoundTag legacy = new CompoundTag();

        public TileEntityLegacyPlaceholder(BlockPos pos, BlockState state) {
            super(BLOCK_ENTITY, pos, state);
        }

        public CompoundTag getLegacyData() {
            return this.legacy;
        }

        @Override
        public void load(CompoundTag tag) {
            super.load(tag);
            this.legacy = tag.getCompound(LegacyConverter.PLACEHOLDER_KEY);
        }

        @Override
        protected void saveAdditional(CompoundTag tag) {
            super.saveAdditional(tag);
            tag.put(LegacyConverter.PLACEHOLDER_KEY, this.legacy.copy());
        }
    }

    /** keeps {@code Legacy} = {Name, Source, Entity}; invisible, no physics, never moves */
    public static final class EntityLegacyPlaceholder extends Entity {
        CompoundTag legacy = new CompoundTag();

        public EntityLegacyPlaceholder(EntityType<? extends EntityLegacyPlaceholder> type, Level level) {
            super(type, level);
            this.noPhysics = true;
            this.setNoGravity(true);
            this.setInvisible(true);
        }

        public CompoundTag getLegacyData() {
            return this.legacy;
        }

        @Override
        protected void defineSynchedData() {
        }

        @Override
        public void tick() {
            // inert: no movement, no physics
        }

        @Override
        public boolean isPickable() {
            return false;
        }

        @Override
        protected void readAdditionalSaveData(CompoundTag tag) {
            this.legacy = tag.getCompound(LegacyConverter.PLACEHOLDER_KEY);
        }

        @Override
        protected void addAdditionalSaveData(CompoundTag tag) {
            tag.put(LegacyConverter.PLACEHOLDER_KEY, this.legacy.copy());
        }
    }

    /** placeholder blocks of other mods' content (no block entity; data in {@link LegacyPlaceholderStore}) */
    public static boolean isPlaceholder(BlockState state) {
        return state.is(OTHER_BLOCK) || state.is(OTHER_AIR);
    }

    /**
     * Another mod's block (or an unnamed numeric id) the conversion could not map: a plain block, the original data is
     * kept per region by {@link LegacyPlaceholderStore}. Replacing / breaking it forgets that data; right clicking the
     * solid one prints what it stands for.
     */
    public static final class BlockOtherModPlaceholder extends net.minecraft.world.level.block.Block {
        private final boolean invisible;

        BlockOtherModPlaceholder(BlockBehaviour.Properties p, boolean invisible) {
            super(p);
            this.invisible = invisible;
        }

        @Override
        public RenderShape getRenderShape(BlockState state) {
            return this.invisible ? RenderShape.INVISIBLE : RenderShape.MODEL;
        }

        @Override
        public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
            return this.invisible ? Shapes.empty() : Shapes.block();
        }

        @Override
        public boolean propagatesSkylightDown(BlockState state, BlockGetter level, BlockPos pos) {
            return this.invisible;
        }

        @Override
        public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
            if (!level.isClientSide && level instanceof net.minecraft.server.level.ServerLevel sl) {
                String s = LegacyPlaceholderStore.get(sl, pos).map(e -> e.name() + ":" + e.meta() + " (" + e.source()
                        + (e.tileEntity() != null ? ", tile entity " + e.tileEntity().getString("id") : "") + ")").orElse("no data");
                player.sendSystemMessage(Component.literal("[RTM] legacy placeholder: " + s));
            }
            return InteractionResult.sidedSuccess(level.isClientSide);
        }

        @Override
        @SuppressWarnings("deprecation")
        public void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean moved) {
            if (!level.isClientSide && !newState.is(this) && level instanceof net.minecraft.server.level.ServerLevel sl) {
                LegacyPlaceholderStore.replaced(sl, pos, "replaced by " + BuiltInRegistries.BLOCK.getKey(newState.getBlock()));
            }
            super.onRemove(state, level, pos, newState, moved);
        }
    }

    /**
     * Item placeholder ({@code Legacy} = {Name, Meta, Source, Tag?}). With {@code Legacy.MappedId} it is an other-mod
     * item mapped to a 1.20.4 item that vanilla's item fixes would have changed; it is normally replaced after those
     * fixes ({@link LegacyConverter#postStacks}) and otherwise when it ticks in an inventory.
     */
    public static final class ItemLegacyPlaceholder extends net.minecraft.world.item.Item {
        ItemLegacyPlaceholder(Properties p) {
            super(p);
        }

        @Override
        public void inventoryTick(net.minecraft.world.item.ItemStack stack, Level level, Entity entity, int slot, boolean selected) {
            if (level.isClientSide || !(entity instanceof Player player) || !stack.hasTag()) return;
            // MappedId: every tick; RTM content ported since the conversion / other mods' restorers: once a second
            CompoundTag t = LegacyConverter.mappedStack(stack.getTag(), stack.getCount());
            net.minecraft.world.item.ItemStack mapped;
            if (t != null) mapped = net.minecraft.world.item.ItemStack.of(t);
            else if (player.tickCount % 20 == slot % 20) mapped = LegacyRestore.restoreStack(stack, level);
            else return;
            if (mapped == null) return;
            net.minecraft.world.entity.player.Inventory inv = player.getInventory();
            for (int i = 0; i < inv.getContainerSize(); i++) {
                if (inv.getItem(i) == stack) {
                    inv.setItem(i, mapped);
                    return;
                }
            }
        }
    }
}
