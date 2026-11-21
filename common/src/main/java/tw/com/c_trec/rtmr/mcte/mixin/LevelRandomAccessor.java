package tw.com.c_trec.rtmr.mcte.mixin;

import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;

/** port: sets Level#random of the constructor-less {@link tw.com.c_trec.rtmr.mcte.world.MiniatureServerLevel} */
@Mixin(Level.class)
public interface LevelRandomAccessor {
    @Mutable
    @Accessor("random")
    void mcte$setRandom(RandomSource random);
}
