package tw.com.c_trec.rtmr.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.biome.Biome;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/**
 * Pack scripts call 1.12 Biome#getTemperature(BlockPos) (the temperature at a height, which decides rain or snow); 1.20.1
 * keeps the same computation as a private method.
 */
@Mixin(Biome.class)
public interface BiomeAccessor {
    @Invoker("getTemperature")
    float rtm$getTemperature(BlockPos pos);
}
