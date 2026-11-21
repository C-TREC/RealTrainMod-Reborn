package tw.com.c_trec.rtmr.mixin;

import net.minecraft.commands.CommandSource;
import net.minecraft.commands.CommandSourceStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * The NGTLib / RTM commands talk to the 1.12 ICommandSender (server console, command block, rcon) the source stack
 * wraps: messages, names, operator checks (see tw.com.c_trec.rtmr.ngtlib.command.LegacyCommand).
 */
@Mixin(CommandSourceStack.class)
public interface CommandSourceStackAccessor {
    @Accessor("source")
    CommandSource rtm$getSource();
}
