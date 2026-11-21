package tw.com.c_trec.rtmr.mcte.mixin;

import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.dimension.LevelStem;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(targets = "net.minecraft.world.level.levelgen.WorldDimensions$1Entry")
public interface WorldDimensionsEntryAccessor {
    @Accessor("key")
    ResourceKey<LevelStem> mcte$key();
}
