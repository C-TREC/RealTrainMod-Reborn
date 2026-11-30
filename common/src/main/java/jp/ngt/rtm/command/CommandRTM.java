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
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import tw.com.c_trec.rtmr.ngtlib.command.LegacyCommand;
import jp.ngt.ngtlib.io.NGTLog;
import jp.ngt.rtm.RTMCore;
import jp.ngt.rtm.entity.train.EntityBogie;
import jp.ngt.rtm.entity.train.EntityTrainBase;
import jp.ngt.rtm.entity.train.parts.EntityVehiclePart;
import jp.ngt.rtm.entity.train.util.Formation;
import jp.ngt.rtm.entity.train.util.FormationEntry;
import jp.ngt.rtm.entity.train.util.TrainState.TrainStateType;
import jp.ngt.rtm.network.PacketNotice;
import net.minecraft.commands.CommandSource;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import net.minecraft.network.chat.Component;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.TagParser;
import net.minecraft.server.level.ServerLevel;
import jp.ngt.rtm.RTMResource;
import jp.ngt.rtm.entity.train.EntityFreightCar;
import jp.ngt.rtm.entity.train.EntityTanker;
import jp.ngt.rtm.entity.train.EntityTrainDieselCar;
import jp.ngt.rtm.entity.train.EntityTrainElectricCar;
import jp.ngt.rtm.entity.train.EntityTrainTest;
import jp.ngt.rtm.entity.train.parts.EntityFloor;
import jp.ngt.rtm.entity.train.util.FormationManager;
import jp.ngt.rtm.item.ItemTrain;
import jp.ngt.rtm.modelpack.ModelPackManager;
import jp.ngt.rtm.modelpack.cfg.TrainConfig;
import jp.ngt.rtm.modelpack.modelset.ResourceSet;
import jp.ngt.rtm.rail.TileEntityLargeRailBase;
import jp.ngt.rtm.rail.util.RailMap;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;

/**
 * 1.12 CommandRTM ("/rtm", 1.12 AE no tab completion, port: see getTabCompletions; permission level 2 and delAllTrain / summon / delRidingFormation as KaizPatchX,
 * user decision 2026-11-12): door / pan / speed of the
 * trains near the player, delete all trains / the ridden formation, dismount, fly speed.
 * <p>
 * port: Brigadier via {@link LegacyCommand}. The root "/rtm" literal is shared with the port's own sub commands
 * ("/rtm packs", permission level 2, and add-on sub commands), so the level requirement is on the 1.12 argument node
 * and the bare "/rtm" checks it itself. Literal sub commands take precedence over the 1.12 arguments only for their
 * exact names ("packs", ...), which 1.12 answered with the help text.
 */
public class CommandRTM {

    /** port (user decision 2026-11-12: K): KaizPatchX level 2 (1.12: CommandBase default 4); command blocks can run it */
    public static final int PERMISSION_LEVEL = 2;

    private static final List<String> stateArray = Arrays.asList("door", "pan", "speed");

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("rtm")
                .executes(ctx -> {
                    if (!ctx.getSource().hasPermission(PERMISSION_LEVEL)) {
                        // as a sender below the level gets for "/rtm <args>" (Brigadier requirement)
                        throw CommandSyntaxException.BUILT_IN_EXCEPTIONS.dispatcherUnknownCommand().create();
                    }
                    return LegacyCommand.run(ctx.getSource(), "rtm", CommandRTM::execute, "");
                })
                .then(LegacyCommand.argument("rtm", CommandRTM::execute, CommandRTM::getTabCompletions)
                        .requires(source -> source.hasPermission(PERMISSION_LEVEL))));
    }

    /** the sub commands of {@link #execute} (KaizPatchX commandList, with the port's aliases; "packs" is a Brigadier literal) */
    private static final List<String> SUB_COMMANDS = Arrays.asList("door", "pan", "speed", "delAllTrain", "dat",
            "delRidingFormation", "drf", "dismount", "flyspeed", "summon");
    private static final List<String> SUMMON_TYPES = Arrays.asList("ModelTrain:EC", "ModelTrain:DC", "ModelTrain:Test", "ModelTrain:CC", "ModelTrain:TC");

    /**
     * port: tab completion (KaizPatchX only the sub command names): the sub commands, door 0-3 / pan 0-1 (the
     * TrainState data), summon &lt;type&gt; &lt;train model of that sub type&gt; &lt;x y z of the looked-at block&gt;.
     * Model names with a space are left out (the 1.12 split cannot pass them to summon).
     */
    public static List<String> getTabCompletions(CommandSourceStack source, String[] args) {
        if (!source.hasPermission(PERMISSION_LEVEL)) {
            return List.of();
        }
        if (args.length == 1) {
            return LegacyCommand.getListOfStringsMatchingLastWord(args, SUB_COMMANDS);
        }
        String sub = args[0].toLowerCase();
        if (args.length == 2) {
            if (sub.equals("door")) {
                return LegacyCommand.getListOfStringsMatchingLastWord(args, "0", "1", "2", "3");
            } else if (sub.equals("pan")) {
                return LegacyCommand.getListOfStringsMatchingLastWord(args, "0", "1");
            }
        }
        if (sub.equals("summon")) {
            if (args.length == 2) {
                return LegacyCommand.getListOfStringsMatchingLastWord(args, SUMMON_TYPES);
            } else if (args.length == 3) {
                return LegacyCommand.getListOfStringsMatchingLastWord(args, trainModelNames(args[1]));
            } else if (args.length <= 6) {
                return LegacyCommand.getTabCompletionCoordinate(source, args, 3);
            }
        }
        return List.of();
    }

    /** the train models whose sub type matches "ModelTrain:&lt;subType&gt;" (as summon checks them), sorted */
    public static List<String> trainModelNames(String type) {
        String[] split = type.split(":");
        if (split.length < 2 || !split[0].equals("ModelTrain")) {
            return List.of();
        }
        List<String> names = new ArrayList<>();
        ModelPackManager mgr = ModelPackManager.INSTANCE;
        mgr.modelSetMapLock.readLock().lock();
        try {
            java.util.Map<String, ResourceSet> map = mgr.allModelSetMap.get(RTMResource.TRAIN_EC.parent);
            if (map != null) {
                for (java.util.Map.Entry<String, ResourceSet> e : map.entrySet()) {
                    ResourceSet set = e.getValue();
                    if (!e.getKey().contains(" ") && !set.isDummy() && set.getConfig() instanceof TrainConfig cfg && split[1].equals(cfg.getSubType())) {
                        names.add(e.getKey());
                    }
                }
            }
        } finally {
            mgr.modelSetMapLock.readLock().unlock();
        }
        names.sort(null);
        return names;
    }

    public static void execute(CommandSourceStack source, String[] args) {
        CommandSource sender = LegacyCommand.sender(source);
        ServerPlayer player = LegacyCommand.getCommandSenderAsPlayer(source);
        // port (user decision 2026-11-12: K): KaizPatchX delAllTrain (any sender; 1.12 "dat" alias kept) and summon
        if (args.length > 0 && (args[0].equalsIgnoreCase("delAllTrain") || args[0].equalsIgnoreCase("dat"))) {
            delAllTrain(source, sender);
            return;
        }
        if (args.length >= 5 && args[0].equalsIgnoreCase("summon")) {
            summon(source, sender, player, args);
            return;
        }
        if (player == null) {
            // 1.12: PlayerNotFoundException caught, nothing happens
            return;
        }

        if (args.length > 0) {
            String subCommand = args[0].toLowerCase();

            if (stateArray.contains(subCommand) && args.length >= 2) {
                try {
                    float val = Float.parseFloat(args[1]);
                    double range = 16.0D; // プレイヤーからの半径

                    List<EntityTrainBase> list = player.level().getEntitiesOfClass(
                            EntityTrainBase.class,
                            new AABB(
                                    player.getX() - range, player.getY() - range, player.getZ() - range,
                                    player.getX() + range, player.getY() + range, player.getZ() + range));

                    for (EntityTrainBase train : list) {
                        if (subCommand.equals("door")) {
                            train.setVehicleState(TrainStateType.Door, (byte) val);
                        } else if (subCommand.equals("pan")) {
                            train.setVehicleState(TrainStateType.Pantograph, (byte) val);
                        } else if (subCommand.equals("speed")) {
                            train.setSpeed(val / 72.0F);
                        }
                    }
                    NGTLog.sendChatMessage(player, "Applied " + subCommand + " to " + list.size() + " trains.");
                } catch (NumberFormatException e) {
                    NGTLog.sendChatMessage(player, "Invalid number format.");
                }
                return;
            }
            if (args[0].equalsIgnoreCase("delRidingFormation")) {
                // port (user decision 2026-11-12: K): KaizPatchX "delRidingFormation" (players only; nothing when not riding)
                if (player.getVehicle() instanceof EntityTrainBase) {
                    Formation formation = ((EntityTrainBase) player.getVehicle()).getFormation();
                    if (formation != null) {
                        int countTrain = formation.size();
                        Arrays.stream(formation.entries).filter(Objects::nonNull).map(entry -> entry.train).forEach(EntityTrainBase::setDead);
                        sender.sendSystemMessage(Component.literal("Deleted " + countTrain + "trains."));
                    }
                }
                return;
            }
            if (args[0].equalsIgnoreCase("drf")) {
                if (player.getVehicle() instanceof EntityTrainBase) {
                    EntityTrainBase ridingTrain = (EntityTrainBase) player.getVehicle();
                    Formation formation = ridingTrain.getFormation();

                    if (formation != null && formation.entries != null) {
                        int count = 0;
                        for (FormationEntry entry : formation.entries) {
                            if (entry != null && entry.train != null) {
                                entry.train.setDead();
                                count++;
                            }
                        }
                        NGTLog.sendChatMessage(player, "Deleted riding formation (" + count + " trains).");
                    } else {
                        ridingTrain.setDead();
                        NGTLog.sendChatMessage(player, "Deleted riding train.");
                    }
                } else {
                    NGTLog.sendChatMessage(player, "You are not riding a train.");
                }
                return;
            }
            if (args[0].equals("dismount")) {
                player.stopRiding(); // 1.12 EntityPlayerMP#dismountRidingEntity
                return;
            }
            if (subCommand.equals("flyspeed") && args.length >= 2) {
                try {
                    float speed = Float.parseFloat(args[1]);
                    float clampedSpeed = Mth.clamp(speed, 0.1F, 10.0F);
                    RTMCore.NETWORK_WRAPPER.sendTo(
                            new PacketNotice(PacketNotice.Side_CLIENT, "flySpeed," + clampedSpeed),
                            player
                    );
                    NGTLog.sendChatMessage(player, "Set fly speed multiplier to " + clampedSpeed);
                } catch (NumberFormatException e) {
                    NGTLog.sendChatMessage(sender, "Invalid number format.");
                }
                return;
            }
            NGTLog.sendChatMessage(sender, "/rtm <door|pan|speed> <value> : Control nearby trains");
            NGTLog.sendChatMessage(sender, "/rtm drf : Delete riding formation");
            NGTLog.sendChatMessage(sender, "/rtm delAllTrain : Delete all train");
            NGTLog.sendChatMessage(sender, "/rtm dat : Delete all train");
            NGTLog.sendChatMessage(sender, "/rtm dismount : Dismount player from vehicle");
            NGTLog.sendChatMessage(sender, "/rtm flyspeed <value> : Set player flying speed");
        }
    }

    /**
     * port (user decision 2026-11-12: K): KaizPatchX "delAllTrain": trains, bogies and floors of the sender's world,
     * then every formation of the FormationManager; three lines (K text, no space before "trains." etc.).
     */
    private static void delAllTrain(CommandSourceStack source, CommandSource sender) {
        // user decision 2026-11-14: count the formations before deleting (1.20 setDead removes the formation at once,
        // so counting afterwards, as KaizPatchX did, reports 0). Only the reported number changes.
        int countFormation = FormationManager.getInstance().getFormations().size();
        int countTrain = 0;
        int countEntity = 0;
        // port: 1.7.10 World#loadedEntityList; a copy, because setDead removes the entity at once in 1.20
        List<Entity> list = new ArrayList<>();
        source.getLevel().getAllEntities().forEach(list::add);
        for (Entity entity0 : list) {
            if (entity0 instanceof EntityTrainBase) {
                ++countTrain;
            } else if (!(entity0 instanceof EntityBogie || entity0 instanceof EntityFloor)) {
                continue;
            }
            ++countEntity;

            if (!entity0.isRemoved()) { // 1.7.10 !isDead
                if (entity0 instanceof EntityTrainBase) {
                    ((EntityTrainBase) entity0).setDead();
                } else if (entity0 instanceof EntityBogie) {
                    ((EntityBogie) entity0).setDead();
                } else {
                    ((EntityFloor) entity0).setDead();
                }
            }
        }
        FormationManager.getInstance().clearFormations();

        sender.sendSystemMessage(Component.literal("Deleted " + countTrain + "trains."));
        sender.sendSystemMessage(Component.literal("Deleted " + countEntity + "entities."));
        sender.sendSystemMessage(Component.literal("Deleted " + countFormation + "formations."));
    }

    /**
     * port (user decision 2026-11-12: K): KaizPatchX "summon &lt;ModelTrain:EC|DC|Test|CC|TC&gt; &lt;model&gt; x y z [yaw] [NBT]"
     * (any sender). K reads args[5] when only 5 arguments are given (exception, kept). The resource state NBT is parsed
     * with the 1.20 SNBT parser (1.7.10 JsonToNBT); 1.7.10 notifyOperators = sendSuccess(..., true).
     */
    private static void summon(CommandSourceStack source, CommandSource sender, ServerPlayer player, String[] s) {
        ServerLevel world = source.getLevel();
        String type = s[1];
        String modelName = s[2];
        int x = Integer.parseInt(s[3]);
        int y = Integer.parseInt(s[4]);
        int z = Integer.parseInt(s[5]);
        float cYaw = 0;
        CompoundTag nbt = new CompoundTag();
        if (s.length >= 7) {
            cYaw = Float.parseFloat(s[6]);
            if (s.length >= 8) {
                // 1.7.10 CommandBase#func_147178_a: the remaining arguments joined with spaces
                String dataMapStr = String.join(" ", Arrays.copyOfRange(s, 7, s.length));
                try {
                    nbt = TagParser.parseTag(dataMapStr);
                } catch (CommandSyntaxException e) {
                    // 1.7.10 en_US "commands.summon.tagError" (no longer a 1.20 key)
                    source.sendSuccess(() -> Component.translatableWithFallback("commands.summon.tagError", "Data tag parsing failed: %s", e.getMessage()), true);
                    return;
                }
            }
        }

        if (type.startsWith("ModelTrain" + ":")) { // TrainConfig.TYPE
            String subType = type.split(":")[1];

            // port: K had one EntityTrain class for EC / Test / DC; the 1.12 classes (as ItemTrain) here
            EntityTrainBase train;
            switch (subType) {
                case "CC":
                    train = new EntityFreightCar(world, "");
                    break;
                case "TC":
                    train = new EntityTanker(world, "");
                    break;
                case "EC":
                    train = new EntityTrainElectricCar(world, "");
                    break;
                case "Test":
                    train = new EntityTrainTest(world, "");
                    break;
                case "DC":
                    train = new EntityTrainDieselCar(world, "");
                    break;
                default:
                    sender.sendSystemMessage(Component.literal(String.format("SubType named %s not found.", subType)));
                    return;
            }

            ResourceSet<TrainConfig> modelSet = ModelPackManager.INSTANCE.getResourceSet(RTMResource.TRAIN_EC.parent, modelName);
            if (modelSet.isDummy() || !modelSet.getConfig().getSubType().equals(subType)) {
                sender.sendSystemMessage(Component.literal(String.format("Model named %s not found in %s.", modelName, type)));
                return;
            }

            RailMap rm0 = TileEntityLargeRailBase.getRailMapFromCoordinates(world, player, x, y, z);
            if (rm0 == null) {
                sender.sendSystemMessage(Component.literal("Rail not found."));
                return;
            }

            int r = 16;
            List<Entity> list = world.getEntities(player, new AABB(x - r, y - 4, z - r, x + r + 1, y + 8, z + r + 1));
            for (Entity entity : list) {
                if (entity instanceof EntityTrainBase || entity instanceof EntityBogie || entity instanceof EntityVehiclePart) {
                    double distanceSq = entity.distanceToSqr(x, y, z);
                    float f0 = modelSet.getConfig().trainDistance + 4.0F;
                    RailMap rm1 = TileEntityLargeRailBase.getRailMapFromCoordinates(world, player, entity.getX(), entity.getY(), entity.getZ());
                    if (distanceSq < f0 * f0 && rm0.equals(rm1)) {
                        source.sendSuccess(() -> Component.translatable("commands.summon.failed"), true);
                        source.sendSuccess(() -> Component.translatable("message.train.obstacle", entity.toString()), true);
                        return;
                    }
                }
            }

            // port: the rail point / yaw / pitch math of K = ItemTrain#computePosRotation with the given yaw; posY in the
            //  1.12 entity convention (K added TRAIN_HEIGHT, see PORTING "getVehicleYOffset")
            ItemTrain.PosRotation pr = ItemTrain.computePosRotation(rm0, x, z, cYaw);
            train.setPositionAndRotation(pr.posX, pr.posY, pr.posZ, pr.yaw, pr.pitch);
            train.getResourceState().readFromNBT(nbt);
            train.getResourceState().setResourceName(modelName); // K setModelName
            train.spawnTrain(world);
            train.updateResourceState(); // K onModelChanged
            // 1.7.10 en_US "commands.summon.success" = "Object successfully summoned"; 1.20 "Summoned new %s"
            source.sendSuccess(() -> Component.translatable("commands.summon.success", train.getDisplayName()), true);
        } else {
            sender.sendSystemMessage(Component.literal(String.format("Type named %s not found.", type)));
        }
    }
}
