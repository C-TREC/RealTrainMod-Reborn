package tw.com.c_trec.rtmr.mixin.client;

import net.minecraft.client.KeyMapping;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** the presses a key has not been asked for yet: a train controller's button adds to them (TrainControllerClient) */
@Mixin(KeyMapping.class)
public interface KeyMappingAccessor {
    @Accessor("clickCount")
    int rtm$getClickCount();

    @Accessor("clickCount")
    void rtm$setClickCount(int count);
}
