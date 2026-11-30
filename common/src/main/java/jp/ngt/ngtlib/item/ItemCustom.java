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

package jp.ngt.ngtlib.item;

import tw.com.c_trec.rtmr.ngtlib.item.ICreativeSubItems;

import jp.ngt.ngtlib.item.ItemArgHolderBase.ItemArgHolder;
import jp.ngt.ngtlib.util.NGTRegHandler;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.ChatFormatting;
import net.minecraft.core.NonNullList;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * 1.12.2 NGT item base. 1.12 {@code setMaxStackSize}/{@code setMaxDamage} after construction become
 * {@link Item.Properties} passed to the constructor.
 */
public class ItemCustom extends Item implements ICreativeSubItems {
    public ItemCustom() {
        this(new Item.Properties());
    }

    public ItemCustom(Item.Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level world, Player player, InteractionHand hand) {
        return this.onItemRightClick((new ItemArgHolder()).setWorld(world).setPlayer(player).setHand(hand));
    }

    protected InteractionResultHolder<ItemStack> onItemRightClick(ItemArgHolder holder) {
        return InteractionResultHolder.pass(holder.getItemStack());
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        float hitX = (float) (context.getClickLocation().x - context.getClickedPos().getX());
        float hitY = (float) (context.getClickLocation().y - context.getClickedPos().getY());
        float hitZ = (float) (context.getClickLocation().z - context.getClickedPos().getZ());
        ItemArgHolder holder = (new ItemArgHolder()).setPlayer(context.getPlayer()).setWorld(context.getLevel())
                .setBlockPos(context.getClickedPos()).setHand(context.getHand()).setFacing(context.getClickedFace())
                .setItemStack(context.getItemInHand());
        return this.onItemUse(holder, hitX, hitY, hitZ).getResult();
    }

    protected InteractionResultHolder<ItemStack> onItemUse(ItemArgHolder holder, float hitX, float hitY, float hitZ) {
        return InteractionResultHolder.pass(holder.getItemStack());
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level world, List<Component> tooltip, TooltipFlag flag) {
        List<String> list = new ArrayList<>();
        this.addInformation(new ItemArgHolder().setItemStack(stack).setWorld(world), list, flag);
        for (String s : list) {
            tooltip.add(Component.literal(s));
        }
        super.appendHoverText(stack, world, tooltip, flag);
        if (Client.isLShiftDown()) {
            jp.ngt.ngtlib.util.Usage.INSTANCE.addTooltipComponents(this, jp.ngt.ngtlib.item.ItemUtil.getMetadata(stack), tooltip);
        } else {
            tooltip.add(Component.literal(ChatFormatting.YELLOW + "= Display Usage with L_Shift ="));
        }
    }

    /** 1.12 addInformation(holder, List&lt;String&gt;, flag) */
    protected void addInformation(ItemArgHolder holder, List<String> list, TooltipFlag flag) {
    }

    /** 1.12 Item#getSubItems default: one stack with meta 0 */
    @Override
    public void getSubItems(CreativeModeTab tab, NonNullList<ItemStack> list) {
        if (this.isInCreativeTab(tab)) {
            list.add(new ItemStack(this));
        }
    }

    /** 1.12 Item#isInCreativeTab */
    protected boolean isInCreativeTab(CreativeModeTab tab) {
        return NGTRegHandler.isInCreativeTab(this, tab);
    }

    /** 1.12 Item#getUnlocalizedName() ("item." + unlocalizedName) */
    public String getUnlocalizedName() {
        return NGTRegHandler.getUnlocalizedName(this);
    }

    /** 1.12 Item#getUnlocalizedName(ItemStack); the translation key is this + ".name" */
    public String getUnlocalizedName(ItemStack stack) {
        return this.getUnlocalizedName();
    }

    @Override
    public String getDescriptionId(ItemStack stack) {
        return this.getUnlocalizedName(stack) + ".name";
    }

    @Environment(EnvType.CLIENT)
    private static final class ClientKeys {
        static boolean lShift() {
            return com.mojang.blaze3d.platform.InputConstants.isKeyDown(
                    net.minecraft.client.Minecraft.getInstance().getWindow().getWindow(), org.lwjgl.glfw.GLFW.GLFW_KEY_LEFT_SHIFT);
        }
    }

    /** tooltips are built on the client only; this keeps the client classes out of the server path */
    private static final class Client {
        static boolean isLShiftDown() {
            return dev.architectury.platform.Platform.getEnv() == EnvType.CLIENT && ClientKeys.lShift();
        }
    }
}
