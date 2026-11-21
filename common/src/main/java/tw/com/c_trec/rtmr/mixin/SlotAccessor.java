package tw.com.c_trec.rtmr.mixin;

import net.minecraft.world.inventory.Slot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;

/** 1.12 Slot#xPos / yPos were mutable (MCTE GuiEditor moves the hotbar slots, PacketResetSlot on the server) */
@Mixin(Slot.class)
public interface SlotAccessor {
    @Mutable
    @Accessor("x")
    void rtm$setX(int x);

    @Mutable
    @Accessor("y")
    void rtm$setY(int y);
}
