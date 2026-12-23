package tw.com.c_trec.rtmr.formation;

import jp.ngt.rtm.modelpack.cfg.TrainConfig;
import jp.ngt.rtm.rail.TileEntityLargeRailBase;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.function.Consumer;

/**
 * Formation tool: keeps a whole formation ({@link FormationPlan}). Right click: the
 * formation screen; right click on a rail: places the formation there ({@link FormationPlacer}, creative mode or an
 * operator with RTM's vehicle permission). The pick block key on a train with the tool in hand reads that train's
 * formation into the tool (client mixin + {@link PacketFormationTool}).
 */
public class ItemFormationTool extends Item {
    /** set by the client: opens the formation screen for the stack in a hand */
    public static Consumer<InteractionHand> openScreen = hand -> {
    };

    /** rtm:formation_tool, in the RTM tools tab */
    public static ItemFormationTool item;

    public ItemFormationTool() {
        super(new Item.Properties().stacksTo(1));
    }

    public static void init() {
        item = jp.ngt.ngtlib.util.NGTRegHandler.register(new ItemFormationTool(), "formation_tool", "rtm:formation_tool",
                jp.ngt.rtm.CreativeTabRTM.TOOLS, jp.ngt.rtm.RTMCore.MODID);
    }

    public static boolean isTool(ItemStack stack) {
        return !stack.isEmpty() && stack.getItem() instanceof ItemFormationTool;
    }

    private static boolean isRail(Level level, Player player, net.minecraft.core.BlockPos pos) {
        return TileEntityLargeRailBase.getRailMapFromCoordinates(level, player, pos.getX(), pos.getY(), pos.getZ()) != null;
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        Level level = context.getLevel();
        Player player = context.getPlayer();
        if (player == null || !isRail(level, player, context.getClickedPos())) {
            return InteractionResult.PASS; // the screen (use)
        }
        if (!level.isClientSide && player instanceof ServerPlayer sp) {
            FormationPlan plan = FormationPlan.of(context.getItemInHand());
            if (FormationPlacer.mayPlace(sp, true)) {
                FormationPlacer.place(sp, plan, context.getClickedPos());
            }
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (level.isClientSide) {
            openScreen.accept(hand);
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        FormationPlan plan = FormationPlan.of(stack);
        if (plan.cars.isEmpty()) {
            tooltip.add(Component.translatable("rtmr.formation.tooltip.empty").withStyle(ChatFormatting.GRAY));
            return;
        }
        double length = 0.0D;
        for (FormationPlan.Car car : plan.cars) {
            TrainConfig cfg = FormationPlan.config(car.model);
            if (cfg != null) length += cfg.trainDistance * 2.0D;
        }
        tooltip.add(Component.translatable("rtmr.formation.tooltip.cars", plan.cars.size(), String.format(java.util.Locale.ROOT, "%.1f", length)).withStyle(ChatFormatting.GRAY));
        int shown = Math.min(plan.cars.size(), 8);
        for (int i = 0; i < shown; ++i) {
            FormationPlan.Car car = plan.cars.get(i);
            boolean known = FormationPlan.trainSet(car.model) != null;
            tooltip.add(Component.literal((i + 1) + ". " + car.model + (car.reversed ? " ⇄" : "")).withStyle(known ? ChatFormatting.DARK_GRAY : ChatFormatting.RED));
        }
        if (plan.cars.size() > shown) {
            tooltip.add(Component.literal("…").withStyle(ChatFormatting.DARK_GRAY));
        }
    }
}
