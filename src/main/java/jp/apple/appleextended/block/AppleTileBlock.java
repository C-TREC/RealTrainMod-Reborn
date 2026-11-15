package jp.apple.appleextended.block;

import jp.ngt.ngtlib.block.BlockUtil;
import jp.ngt.ngtlib.block.ITickableTileEntity;
import jp.ngt.ngtlib.block.LegacyBlockProps;
import jp.ngt.ngtlib.util.NGTRegHandler;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.phys.BlockHitResult;

import java.util.ArrayList;
import java.util.List;

/**
 * port: a plain 1.12 {@code net.minecraft.block.Block} with a tile entity ({@code hasTileEntity} /
 * {@code ITileEntityProvider}), as the AppleExtended ARSE / ARTPE blocks are: block model rendering, 1.12 default
 * drops (the block's ItemBlock x1, kept with the explosion chance), ITickable tile entities ticking on both sides,
 * {@code onBlockActivated} returning true = the click is used on both sides.
 */
public abstract class AppleTileBlock extends Block implements EntityBlock {
    protected final LegacyBlockProps legacyProps;

    protected AppleTileBlock(LegacyBlockProps props) {
        super(props.build());
        this.legacyProps = props;
    }

    /** 1.12 createNewTileEntity / createTileEntity */
    protected abstract BlockEntity createNewTileEntity(BlockPos pos, BlockState state);

    @Override
    public final BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return this.createNewTileEntity(pos, state);
    }

    @Override
    @SuppressWarnings("unchecked")
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return NGTRegHandler.isTickingType(type) ? (l, p, s, be) -> ((ITickableTileEntity) be).update() : null;
    }

    /** 1.12 ambient occlusion value (see LegacyBlockProps#getShadeBrightness) */
    @Override
    public float getShadeBrightness(BlockState state, BlockGetter level, BlockPos pos) {
        return this.legacyProps.getShadeBrightness();
    }

    /** 1.12 default drops: Item.getItemFromBlock(this) x1, damageDropped 0, kept with the explosion chance */
    @Override
    public List<ItemStack> getDrops(BlockState state, LootParams.Builder builder) {
        List<ItemStack> list = new ArrayList<>();
        ItemStack stack = new ItemStack(this);
        if (!stack.isEmpty()) {
            list.add(stack);
        }
        return BlockUtil.applyExplosionChance(list, builder);
    }

    @Override
    public InteractionResult use(BlockState state, Level world, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        float hitX = (float) (hit.getLocation().x - pos.getX());
        float hitY = (float) (hit.getLocation().y - pos.getY());
        float hitZ = (float) (hit.getLocation().z - pos.getZ());
        boolean b = this.onBlockActivated(world, pos, state, player, hand, hit.getDirection(), hitX, hitY, hitZ);
        return b ? InteractionResult.sidedSuccess(world.isClientSide) : InteractionResult.PASS;
    }

    /** 1.12 Block#onBlockActivated */
    protected boolean onBlockActivated(Level world, BlockPos pos, BlockState state, Player player, InteractionHand hand,
                                       Direction facing, float hitX, float hitY, float hitZ) {
        return false;
    }
}
