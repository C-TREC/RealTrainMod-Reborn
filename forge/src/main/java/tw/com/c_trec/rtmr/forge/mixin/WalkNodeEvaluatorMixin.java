package tw.com.c_trec.rtmr.forge.mixin;

import com.llamalad7.mixinextras.sugar.Local;
import tw.com.c_trec.rtmr.platform.RtmPlatform;
import tw.com.c_trec.rtmr.platform.forge.RtmPlatformImpl;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.pathfinder.BlockPathTypes;
import net.minecraft.world.level.pathfinder.WalkNodeEvaluator;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * RtmPlatform#registerDynamicPathNodeType on Forge, at the points of Fabric API's LandPathNodeMakerMixin (priority 999
 * as there): right after the block state is read in getBlockPathTypeRaw (neighbor = false) and checkNeighbourBlocks
 * (neighbor = true), a non-null type of the block's provider is the result.
 */
@Mixin(value = WalkNodeEvaluator.class, priority = 999)
public abstract class WalkNodeEvaluatorMixin {
    @Inject(method = "getBlockPathTypeRaw", cancellable = true, at = @At(value = "INVOKE_ASSIGN",
            target = "Lnet/minecraft/world/level/BlockGetter;getBlockState(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/block/state/BlockState;"))
    private static void rtm$dynamicType(BlockGetter world, BlockPos pos, CallbackInfoReturnable<BlockPathTypes> cir, @Local BlockState state) {
        RtmPlatform.DynamicPathNodeType p = RtmPlatformImpl.PATH_NODE_TYPES.get(state.getBlock());
        BlockPathTypes t = p == null ? null : p.getPathNodeType(state, world, pos, false);
        if (t != null) {
            cir.setReturnValue(t);
        }
    }

    @Inject(method = "checkNeighbourBlocks", cancellable = true, at = @At(value = "INVOKE_ASSIGN",
            target = "Lnet/minecraft/world/level/BlockGetter;getBlockState(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/block/state/BlockState;"))
    private static void rtm$dynamicNeighborType(BlockGetter world, BlockPos.MutableBlockPos pos, BlockPathTypes type, CallbackInfoReturnable<BlockPathTypes> cir,
                                                @Local BlockState state) {
        RtmPlatform.DynamicPathNodeType p = RtmPlatformImpl.PATH_NODE_TYPES.get(state.getBlock());
        BlockPathTypes t = p == null ? null : p.getPathNodeType(state, world, pos, true);
        if (t != null) {
            cir.setReturnValue(t);
        }
    }
}
