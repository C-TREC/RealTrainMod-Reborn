/*
 *
 *  * AppleExtended
 *  *
 *  * Original code (c) 2020 anatawa12 and other contributors.
 *  * Modifications (c) 2026 Applepie.
 *  * Modifications (c) 2026 C-TREC (RealTrainMod:Reborn): ported to Minecraft 1.20.1 (Fabric / Forge).
 *  *
 *  * This file is part of AppleExtended, which is a derivative work of fixRTM.
 *  * Both are licensed under the GNU Lesser General Public License version 3.
 *  * See LICENSE.txt in the mod root for full license text.
 *
 *
 */

package jp.ngt.rtm.command;

import com.mojang.brigadier.CommandDispatcher;
import tw.com.c_trec.rtmr.ngtlib.command.LegacyCommand;
import jp.ngt.ngtlib.command.CommandNGT;
import jp.ngt.ngtlib.io.NGTLog;
import jp.ngt.rtm.entity.train.util.TrainState;
import jp.ngt.rtm.entity.train.util.TrainState.TrainStateType;
import jp.ngt.rtm.modelpack.IResourceSelector;
import net.minecraft.commands.CommandSource;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

/**
 * 1.12 CommandMCtrl ("/mctrl &lt;target&gt; &lt;order&gt; &lt;value&gt;", permission level 0, 1.12 AppleExtended no
 * tab completion):
 * controls trains / vehicles / artillery ({@link ModelCtrl}). Here: a Brigadier command via {@link LegacyCommand};
 * tab completion as KaizPatchX and more (see {@link #getTabCompletions}).
 * level 2 like /ngt ({@link CommandNGT#canUse}): at level 0 any player could drive every train and fire every artillery
 * of the world; command blocks (level 2) and the owner of a single player world keep it.
 */
public class CommandMCtrl {
    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(LegacyCommand.build("mctrl", 0, CommandMCtrl::execute, CommandMCtrl::getTabCompletions)
                .requires(CommandNGT::canUse));
    }

    /** the orders of {@link ModelCtrl} (its matchers; "dm:" / "state:" take the name after the colon) */
    private static final List<String> ORDERS = Arrays.asList("notch", "dir", "dm:", "state:", "move", "addYaw", "addPitch", "fire");

    /**
     * tab completion (KaizPatchX: "@a @n @r" and "notch dir dm: state:"): &lt;target&gt; help, @a, @n, @r:
     * and the names of the controllable entities of the world (without spaces); &lt;order&gt; every ModelCtrl order,
     * "dm:&lt;key&gt;" from the data maps of the targets, "state:&lt;type&gt;" for the state types that have named
     * states; &lt;value&gt; notch -8..5, dir 0 / 1, the TrainState names of a "state:" type, fire 1.
     */
    public static List<String> getTabCompletions(CommandSourceStack source, String[] args) {
        if (args.length == 1) {
            Set<String> list = new LinkedHashSet<>(Arrays.asList("help", "@a", "@n", "@r:"));
            Set<String> names = new TreeSet<>();
            for (Entity entity : source.getLevel().getAllEntities()) {
                if (isControllable(entity)) {
                    String name = entity.getName().getString();
                    if (!name.isEmpty() && !name.contains(" ")) names.add(name);
                }
            }
            list.addAll(names);
            return LegacyCommand.getListOfStringsMatchingLastWord(args, list);
        }
        if (args[0].equals("help")) {
            return List.of();
        }
        if (args.length == 2) {
            String typed = args[1];
            if (typed.startsWith("dm:")) {
                Set<String> keys = new TreeSet<>();
                for (Object obj : targets(source, args[0], ModelCtrl.DATA_MAP)) {
                    keys.addAll(((IResourceSelector) obj).getResourceState().getDataMap().getEntries().keySet());
                }
                List<String> list = new ArrayList<>();
                keys.stream().filter(k -> !k.contains(" ")).forEach(k -> list.add("dm:" + k));
                return LegacyCommand.getListOfStringsMatchingLastWord(args, list);
            } else if (typed.startsWith("state:")) {
                List<String> list = new ArrayList<>();
                for (TrainStateType type : TrainStateType.values()) {
                    if (Arrays.stream(TrainState.values()).anyMatch(s -> s.type == type)) list.add("state:" + type.name());
                }
                return LegacyCommand.getListOfStringsMatchingLastWord(args, list);
            }
            return LegacyCommand.getListOfStringsMatchingLastWord(args, ORDERS);
        }
        if (args.length == 3) {
            String order = args[1];
            if (order.equals("notch")) {
                List<String> list = new ArrayList<>();
                for (int i = -8; i <= 5; ++i) list.add(Integer.toString(i));
                return LegacyCommand.getListOfStringsMatchingLastWord(args, list);
            } else if (order.equals("dir")) {
                return LegacyCommand.getListOfStringsMatchingLastWord(args, "0", "1");
            } else if (order.equals("fire")) {
                return LegacyCommand.getListOfStringsMatchingLastWord(args, "1");
            } else if (order.startsWith("state:")) {
                String typeName = order.substring("state:".length());
                List<String> list = new ArrayList<>();
                for (TrainState state : TrainState.values()) {
                    if (state.type.name().equals(typeName)) list.add(state.name());
                }
                return LegacyCommand.getListOfStringsMatchingLastWord(args, list);
            }
        }
        return List.of();
    }

    private static boolean isControllable(Entity entity) {
        for (ModelCtrl ctrl : ModelCtrl.values()) {
            if (ctrl != ModelCtrl.NO_FUNC && ctrl.filter.match(entity)) return true;
        }
        return false;
    }

    /** the targets {@link #execute} would use; none for a filter it cannot read (e.g. an unfinished "@r:") */
    private static List targets(CommandSourceStack source, String filter, ModelCtrl ctrl) {
        try {
            return getTargets(source, filter, ctrl);
        } catch (RuntimeException e) {
            return List.of();
        }
    }

    public static void execute(CommandSourceStack source, String[] args) {
        CommandSource sender = LegacyCommand.sender(source);
        if (args.length == 0 || "help".equals(args[0])) {
            help(sender);
            return;
        }

        if (args.length < 3) {
            NGTLog.sendChatMessage(sender, "Invalid command.");
            return;
        }

        ModelCtrl ctrl = ModelCtrl.getCommand(args[1]);
        List list = getTargets(source, args[0], ctrl);
        if (list.isEmpty()) {
            NGTLog.sendChatMessage(sender, "Target not found.");
            return;
        }

        for (Object obj : list) {
            ctrl.executor.exec(obj, sender, args[1], args[2]);
        }
    }

    private static List getTargets(CommandSourceStack player, String filter, ModelCtrl ctrl) {
        List list = new ArrayList<>();
        // 1.12 ICommandSender#getEntityWorld().loadedEntityList -> the source level's entities (a copy: the
        //  orders may add / remove entities); getPosition as 1.12 (see LegacyCommand#getPosition)
        List<Entity> allEntities = new ArrayList<>();
        player.getLevel().getAllEntities().forEach(allEntities::add);
        BlockPos pos = LegacyCommand.getPosition(player);
        double distanceSq = Double.MAX_VALUE;
        for (Entity entity : allEntities) {
            if (ctrl.filter.match(entity)) {
                if (filter.equals("@a")) {
                    list.add(entity);
                } else if (filter.equals("@n")) {
                    // 1.12: distanceSq is never updated, so "@n" ends with the last matching entity (kept)
                    double d1 = pos.distToLowCornerSqr(entity.getX(), entity.getY(), entity.getZ()); // 1.12 Entity#getDistanceSq(BlockPos)
                    if (d1 < distanceSq) {
                        list.clear();
                        list.add(entity);
                    }
                } else if (filter.startsWith("@r")) {
                    int range = Integer.valueOf(filter.replace("@r:", ""));
                    double d1 = pos.distToLowCornerSqr(entity.getX(), entity.getY(), entity.getZ());
                    if (d1 <= range * range) {
                        list.add(entity);
                    }
                } else if (filter.equals(entity.getName().getString())) {
                    list.add(entity);
                }
            }
        }
        return list;
    }

    private static void help(CommandSource player) {
        NGTLog.sendChatMessage(player, "Target filter -> @a...all, @n...nearest, @r:00...range, or name");
        for (ModelCtrl mc : ModelCtrl.values()) {
            if (!mc.discription.isEmpty()) {
                NGTLog.sendChatMessage(player, mc.discription);
            }
        }
    }
}
