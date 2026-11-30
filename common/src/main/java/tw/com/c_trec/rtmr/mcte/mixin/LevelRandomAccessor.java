package tw.com.c_trec.rtmr.mcte.mixin;

import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * port: sets the final fields of the constructor-less level views {@link tw.com.c_trec.rtmr.mcte.world.MiniatureServerLevel}
 * (random) and {@link tw.com.c_trec.rtmr.ngtlib.world.FakeWorldClientLevel} (random, isClientSide)
 */
@Mixin(Level.class)
public interface LevelRandomAccessor {
    @Mutable
    @Accessor("random")
    void mcte$setRandom(RandomSource random);

    @Mutable
    @Accessor("isClientSide")
    void mcte$setClientSide(boolean clientSide);
}
