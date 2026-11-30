package tw.com.c_trec.rtmr.mixin;

import dev.architectury.platform.Platform;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import tw.com.c_trec.rtmr.compat.legacy.ForgeTileData;

/**
 * port: Forge 1.12 {@code TileEntity#getTileData()} (customTileData), see {@link ForgeTileData}. Forge wrote it as
 * "ForgeData" when it existed and read it back when the tag had it, at the same places Forge 1.20 does
 * ({@code BlockEntity#saveAdditional} / {@code #load}, which subclasses call through super).
 * <p>
 * On Forge 1.20 the loader still has it ({@code BlockEntity#getPersistentData}): RTM uses that one and stores nothing of
 * its own here, so a second "ForgeData" write never replaces the data other mods keep in it. Only Fabric keeps the
 * compound here. Written as a copy, like Forge 1.20 (the chunk is saved off the server thread).
 */
@Mixin(BlockEntity.class)
public abstract class BlockEntityForgeDataMixin implements ForgeTileData.Holder {
    @Unique
    private CompoundTag rtm$forgeTileData;

    @Override
    public CompoundTag rtm$getForgeTileData() {
        if (this.rtm$forgeTileData == null) {
            this.rtm$forgeTileData = new CompoundTag();
        }
        return this.rtm$forgeTileData;
    }

    @Inject(method = "saveAdditional", at = @At("HEAD"))
    private void rtm$saveForgeTileData(CompoundTag tag, CallbackInfo ci) {
        if (this.rtm$forgeTileData != null && !Platform.isForge()) {
            tag.put("ForgeData", this.rtm$forgeTileData.copy());
        }
    }

    @Inject(method = "load", at = @At("HEAD"))
    private void rtm$loadForgeTileData(CompoundTag tag, CallbackInfo ci) {
        if (!Platform.isForge() && tag.contains("ForgeData", Tag.TAG_COMPOUND)) {
            this.rtm$forgeTileData = tag.getCompound("ForgeData");
        }
    }
}
