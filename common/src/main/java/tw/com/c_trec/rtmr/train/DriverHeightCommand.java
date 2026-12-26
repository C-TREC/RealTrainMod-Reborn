package tw.com.c_trec.rtmr.train;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import jp.ngt.rtm.RTMCore;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import org.jetbrains.annotations.Nullable;
import tw.com.c_trec.rtmr.network.PacketDriverHeight;

/**
 * {@code /rtm driverheight}: shows which version's height the player who runs it has in the driver position; with
 * {@code 1.7.10} or {@code 1.12.2} changes it. For every player, without a permission level: it only reaches the
 * sender's own client, which keeps the setting.
 */
public final class DriverHeightCommand {
    private DriverHeightCommand() {
    }

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        LiteralArgumentBuilder<CommandSourceStack> node = Commands.literal("driverheight")
                .requires(CommandSourceStack::isPlayer)
                .executes(ctx -> tell(ctx.getSource(), null));
        for (DriverHeight height : DriverHeight.values()) {
            node.then(Commands.literal(height.configValue).executes(ctx -> tell(ctx.getSource(), height)));
        }
        dispatcher.register(Commands.literal("rtm").then(node));
    }

    private static int tell(CommandSourceStack source, @Nullable DriverHeight height) throws CommandSyntaxException {
        RTMCore.NETWORK_WRAPPER.sendTo(new PacketDriverHeight(height), source.getPlayerOrException());
        return 1;
    }
}
