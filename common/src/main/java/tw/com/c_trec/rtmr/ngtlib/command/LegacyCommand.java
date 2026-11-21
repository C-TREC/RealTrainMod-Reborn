package tw.com.c_trec.rtmr.ngtlib.command;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import tw.com.c_trec.rtmr.mixin.CommandSourceStackAccessor;
import net.minecraft.commands.CommandSource;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.rcon.RconConsoleSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;

import org.jetbrains.annotations.Nullable;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.concurrent.CompletableFuture;

/**
 * port: the 1.12 {@code CommandBase} / {@code CommandHandler} contract on Brigadier, so the NGTLib / RTM commands keep
 * their 1.12 parsing. Each command is {@code literal(name)} with the 1.12 permission level as its requirement,
 * executable bare and with one greedy string argument that is split exactly as 1.12 {@code CommandHandler} did
 * ({@code "name args".split(" ")} minus the name: repeated spaces give empty arguments, trailing spaces are dropped).
 * Tab completion gets the 1.12 argument array ({@code split(" ", -1)}) and replaces the last word; it runs on the
 * server (see {@link #suggestions}). port: every command has a completer now (1.12 AppleExtended only /permit,
 * KaizPatchX also /rtm and /mctrl), see PORTING.md.
 * <p>
 * Differences that come from 1.20 Brigadier (listed in PORTING.md): a sender below the permission level gets
 * "Unknown or incomplete command" instead of 1.12 "You do not have permission to use this command."; an exception
 * thrown by a command gives the 1.20 "command.failed" message (1.12 "commands.generic.exception"); /help shows the
 * Brigadier usage instead of the 1.12 "commands.*.usage" text.
 */
public final class LegacyCommand {
    private LegacyCommand() {
    }

    /** 1.12 {@code ICommand#execute(server, sender, args)} */
    @FunctionalInterface
    public interface Executor {
        void execute(CommandSourceStack source, String[] args) throws CommandSyntaxException;
    }

    /** 1.12 {@code ICommand#getTabCompletions(server, sender, args, pos)} */
    @FunctionalInterface
    public interface Completer {
        List<String> complete(CommandSourceStack source, String[] args);
    }

    /** the command node; {@code completer} null = no tab completion (1.12 CommandBase default: empty list) */
    public static LiteralArgumentBuilder<CommandSourceStack> build(String name, int permissionLevel, Executor executor, @Nullable Completer completer) {
        return Commands.literal(name)
                .requires(source -> source.hasPermission(permissionLevel))
                .executes(ctx -> run(ctx.getSource(), name, executor, ""))
                .then(argument(name, executor, completer));
    }

    /** only the argument node (for a root literal shared with other sub commands, see CommandRTM) */
    public static RequiredArgumentBuilder<CommandSourceStack, String> argument(String name, Executor executor, @Nullable Completer completer) {
        RequiredArgumentBuilder<CommandSourceStack, String> arg = Commands.argument("args", StringArgumentType.greedyString())
                .executes(ctx -> run(ctx.getSource(), name, executor, StringArgumentType.getString(ctx, "args")));
        if (completer != null) {
            arg.suggests(suggestions(name, completer));
        }
        return arg;
    }

    /**
     * the suggestion provider of a 1.12 greedy argument (also for commands that build their own greedy node, e.g.
     * /mcte). It is a custom provider, so the server sends it to clients as "ask server": the client (also a plain
     * client on a dedicated server) asks the server, which runs the completer.
     */
    public static SuggestionProvider<CommandSourceStack> suggestions(String name, Completer completer) {
        return (ctx, builder) -> suggest(ctx.getSource(), name, completer, builder);
    }

    public static int run(CommandSourceStack source, String name, Executor executor, String rest) throws CommandSyntaxException {
        executor.execute(source, splitArgs(name, rest));
        return 1;
    }

    /** 1.12 CommandHandler#executeCommand: {@code rawCommand.split(" ")}, then dropFirstString */
    public static String[] splitArgs(String name, String rest) {
        String[] all = (name + " " + rest).split(" ");
        return Arrays.copyOfRange(all, 1, all.length);
    }

    private static CompletableFuture<Suggestions> suggest(CommandSourceStack source, String name, Completer completer, SuggestionsBuilder builder) {
        String typed = builder.getRemaining();
        // 1.12 CommandHandler#getTabCompletions: input.split(" ", -1), dropFirstString
        String[] all = (name + " " + typed).split(" ", -1);
        String[] args = Arrays.copyOfRange(all, 1, all.length);
        List<String> list;
        try {
            list = completer.complete(source, args);
        } catch (RuntimeException e) {
            // a completer never breaks the chat input (1.12 CommandHandler let it reach the packet handler)
            return builder.buildFuture();
        }
        if (list == null || list.isEmpty()) {
            return builder.buildFuture();
        }
        SuggestionsBuilder last = builder.createOffset(builder.getStart() + typed.lastIndexOf(' ') + 1);
        for (String s : list) {
            last.suggest(s);
        }
        return last.buildFuture();
    }

    // ------------------------------------------------------------------------------------- 1.12 ICommandSender

    /** the CommandSourceStack's own source (server, command block, rcon, player...) */
    public static CommandSource rawSource(CommandSourceStack source) {
        return ((CommandSourceStackAccessor) source).rtm$getSource();
    }

    /**
     * the 1.12 ICommandSender: the executing entity (a player, a command block minecart, "execute as"), else the
     * source itself (server console, command block, rcon). Messages, names and NGT permission checks use it.
     */
    public static CommandSource sender(CommandSourceStack source) {
        Entity entity = source.getEntity();
        return entity != null ? entity : rawSource(source);
    }

    /** 1.12 CommandBase#getCommandSenderAsPlayer; null where 1.12 threw PlayerNotFoundException */
    @Nullable
    public static ServerPlayer getCommandSenderAsPlayer(CommandSourceStack source) {
        return source.getEntity() instanceof ServerPlayer player ? player : null;
    }

    /**
     * 1.12 ICommandSender#getPosition: entities {@code new BlockPos(posX, posY + 0.5, posZ)}, the server console and
     * rcon {@code BlockPos.ORIGIN}, command blocks their block
     */
    public static BlockPos getPosition(CommandSourceStack source) {
        Entity entity = source.getEntity();
        if (entity != null) {
            return BlockPos.containing(entity.getX(), entity.getY() + 0.5D, entity.getZ());
        }
        CommandSource raw = rawSource(source);
        if (raw instanceof MinecraftServer || raw instanceof RconConsoleSource) {
            return BlockPos.ZERO;
        }
        return BlockPos.containing(source.getPosition());
    }

    /** 1.12 ICommandSender#getName (players: the player name; console "Server"; command blocks their name, "@") */
    public static String getName(CommandSource sender) {
        if (sender instanceof Entity entity) {
            return entity.getName().getString();
        } else if (sender instanceof MinecraftServer) {
            return "Server";
        } else if (sender instanceof RconConsoleSource) {
            return "Rcon";
        } else if (sender instanceof net.minecraft.world.level.BaseCommandBlock block) {
            return block.getName().getString();
        }
        return String.valueOf(sender);
    }

    // ------------------------------------------------------------------------------------------ 1.12 CommandBase

    /** 1.12 CommandBase#doesStringStartWith */
    public static boolean doesStringStartWith(String original, String region) {
        return region.regionMatches(true, 0, original, 0, original.length());
    }

    /** 1.12 MinecraftServer#getOnlinePlayerNames */
    public static List<String> getOnlinePlayerNames(CommandSourceStack source) {
        return Arrays.asList(source.getServer().getPlayerNames());
    }

    /**
     * 1.12 {@code targetPos} of the tab completion packet (the block the client looked at, objectMouseOver): the
     * server traces the player's view itself (reach 5 in creative, 4.5 otherwise), so a plain client needs nothing;
     * null for other senders or when no block is hit
     */
    @Nullable
    public static BlockPos getTargetBlock(CommandSourceStack source) {
        if (source.getEntity() instanceof ServerPlayer player) {
            HitResult hit = player.pick(player.isCreative() ? 5.0D : 4.5D, 1.0F, false);
            if (hit.getType() == HitResult.Type.BLOCK && hit instanceof BlockHitResult block) {
                return block.getBlockPos();
            }
        }
        return null;
    }

    /**
     * 1.12 CommandBase#getTabCompletionCoordinate for integer x y z arguments starting at {@code index}: the
     * coordinate of the looked-at block. port: without one, the sender's block ({@link #getPosition}) instead of
     * 1.12 "~", because the ported commands parse the numbers with Integer.parseInt (no relative coordinates). At
     * the x / y position also the rest of the position in one ("x y z", "y z"), as the 1.20 block position argument.
     */
    public static List<String> getTabCompletionCoordinate(CommandSourceStack source, String[] args, int index) {
        BlockPos pos = getTargetBlock(source);
        if (pos == null) {
            pos = getPosition(source);
        }
        int i = args.length - 1;
        List<String> list = new ArrayList<>();
        if (i == index) {
            list.add(pos.getX() + " " + pos.getY() + " " + pos.getZ());
            list.add(Integer.toString(pos.getX()));
        } else if (i == index + 1) {
            list.add(pos.getY() + " " + pos.getZ());
            list.add(Integer.toString(pos.getY()));
        } else if (i == index + 2) {
            list.add(Integer.toString(pos.getZ()));
        } else {
            return list;
        }
        return getListOfStringsMatchingLastWord(args, list);
    }

    /** 1.12 CommandBase#getListOfStringsMatchingLastWord(String[], String...) */
    public static List<String> getListOfStringsMatchingLastWord(String[] args, String... possibilities) {
        return getListOfStringsMatchingLastWord(args, Arrays.asList(possibilities));
    }

    /** 1.12 CommandBase#getListOfStringsMatchingLastWord(String[], Collection) */
    public static List<String> getListOfStringsMatchingLastWord(String[] args, Collection<?> possibleCompletions) {
        String s = args[args.length - 1];
        List<String> list = new ArrayList<>();
        if (!possibleCompletions.isEmpty()) {
            for (Object o : possibleCompletions) {
                String s1 = String.valueOf(o);
                if (doesStringStartWith(s, s1)) {
                    list.add(s1);
                }
            }
            if (list.isEmpty()) {
                for (Object o : possibleCompletions) {
                    if (o instanceof ResourceLocation && doesStringStartWith(s, ((ResourceLocation) o).getPath())) {
                        list.add(String.valueOf(o));
                    }
                }
            }
        }
        return list;
    }
}
