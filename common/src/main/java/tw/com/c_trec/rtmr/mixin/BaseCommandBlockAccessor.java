package tw.com.c_trec.rtmr.mixin;

import net.minecraft.world.level.BaseCommandBlock;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * Pack scripts write 1.7.10 / 1.12 CommandBlockLogic#commandStored directly: that only replaces the command
 * (setCommand also resets the success count).
 */
@Mixin(BaseCommandBlock.class)
public interface BaseCommandBlockAccessor {
    @Accessor("command")
    void rtm$setCommandField(String command);
}
