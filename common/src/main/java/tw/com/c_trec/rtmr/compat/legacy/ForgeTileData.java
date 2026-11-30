package tw.com.c_trec.rtmr.compat.legacy;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.entity.BlockEntity;
import tw.com.c_trec.rtmr.platform.RtmPlatform;

/**
 * Forge 1.12 {@code TileEntity#getTileData()}: a free-form compound per tile entity, created on first use, saved with
 * the tile entity under {@code "ForgeData"} (Forge TileEntity#writeInternal, only when it exists) and read back by
 * readFromNBT when the tag has it. Pack scripts keep their own data there (SuperRailBuilderX AppleExtended target:
 * roadbed ownership records on rail cores / bases).
 * <p>
 * 1.12 did not sync it on its own, but it went wherever the tile entity's NBT went: writeInternal is part of every
 * writeToNBT, and RTM tile entities send their whole writeToNBT as update tag / packet (NGT TileEntityCustom), so
 * clients had it too. The port does the same: {@code TileEntityCustom#writeToNBT} writes it, the client's load reads it.
 * <p>
 * Storage: Forge 1.20 still has it ({@code BlockEntity#getPersistentData}, "ForgeData" in BlockEntity#load /
 * saveAdditional), so RTM uses Forge's own compound there; on Fabric {@code tw.com.c_trec.rtmr.mixin.BlockEntityForgeDataMixin}
 * adds it to every block entity with the same NBT key, so a converted 1.12 world's ForgeData is read back.
 */
public final class ForgeTileData {
    private ForgeTileData() {
    }

    /** implemented by {@link BlockEntity} through BlockEntityForgeDataMixin */
    public interface Holder {
        CompoundTag rtm$getForgeTileData();
    }

    /** 1.12 {@code tileEntity.getTileData()} (created on first use, as Forge did) */
    public static CompoundTag get(BlockEntity blockEntity) {
        CompoundTag loader = RtmPlatform.loaderBlockEntityData(blockEntity);
        return loader != null ? loader : ((Holder) blockEntity).rtm$getForgeTileData();
    }
}
