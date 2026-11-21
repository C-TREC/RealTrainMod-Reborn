package tw.com.c_trec.rtmr.mixin;

import com.mojang.serialization.Dynamic;
import it.unimi.dsi.fastutil.objects.Object2IntMap;
import net.minecraft.util.datafix.fixes.BlockStateData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * The flattening table's pre-1.13 block states ("{Name:'minecraft:wool',Properties:{color:'white'}}" -> id << 4 | meta):
 * the 1.12 property names / values of a legacy block state (pack scripts' IBlockState#getProperties).
 */
@Mixin(BlockStateData.class)
public interface BlockStateDataAccessor {
    @Accessor("ID_BY_OLD")
    static Object2IntMap<Dynamic<?>> rtm$getIdByOld() {
        throw new AssertionError();
    }
}
