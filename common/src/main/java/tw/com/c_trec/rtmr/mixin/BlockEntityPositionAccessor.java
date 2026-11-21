package tw.com.c_trec.rtmr.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;

/** 1.12 TileEntity#setPos (pack scripts move a tile entity before placing it; 1.20 has no setter) */
@Mixin(BlockEntity.class)
public interface BlockEntityPositionAccessor {
    @Mutable
    @Accessor("worldPosition")
    void rtmr$setWorldPosition(BlockPos pos);
}
