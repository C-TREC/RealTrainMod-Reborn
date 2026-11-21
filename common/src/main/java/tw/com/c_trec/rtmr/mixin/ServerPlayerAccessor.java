package tw.com.c_trec.rtmr.mixin;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.AbstractContainerMenu;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

/** Forge 1.12 openGui on a server player (tw.com.c_trec.rtmr.compat.gui.LegacyGuiHandler) */
@Mixin(ServerPlayer.class)
public interface ServerPlayerAccessor {
    @Accessor("containerCounter")
    int rtm$getContainerCounter();

    @Invoker("nextContainerCounter")
    void rtm$nextContainerCounter();

    @Invoker("initMenu")
    void rtm$initMenu(AbstractContainerMenu menu);
}
