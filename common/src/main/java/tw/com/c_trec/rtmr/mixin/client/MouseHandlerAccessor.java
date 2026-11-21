package tw.com.c_trec.rtmr.mixin.client;

import net.minecraft.client.MouseHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** dev GUI test (-Drtm.guitest): places the cursor for simulated clicks */
@Mixin(MouseHandler.class)
public interface MouseHandlerAccessor {
    @Accessor("xpos")
    void rtm$setXpos(double x);

    @Accessor("ypos")
    void rtm$setYpos(double y);
}
