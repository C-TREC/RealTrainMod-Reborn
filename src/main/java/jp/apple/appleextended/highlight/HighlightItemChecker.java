/*
 *
 *  * AppleExtended
 *  *
 *  * Original code (c) 2020 anatawa12 and other contributors.
 *  * Modifications (c) 2026 Applepie.
 *  *
 *  * This file is part of AppleExtended, which is a derivative work of fixRTM.
 *  * Both are licensed under the GNU Lesser General Public License version 3.
 *  * See LICENSE.txt in the mod root for full license text.
 *
 *
 */

package jp.apple.appleextended.highlight;

import jp.ngt.ngtlib.item.ItemUtil;
import jp.ngt.rtm.item.ItemInstalledObject;
import jp.ngt.rtm.item.ItemWire;
import jp.ngt.mcte.item.ItemMiniature;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

@Environment(EnvType.CLIENT)
public class HighlightItemChecker {
    private HighlightItemChecker() {
    }

    public static boolean isHoldingConnectorItem(Player player) {
        return isConnectorItem(player.getMainHandItem())
                || isConnectorItem(player.getOffhandItem());
    }

    public static boolean isConnectorItem(ItemStack stack) {
        if (stack.isEmpty()) return false;
        if (!(stack.getItem() instanceof ItemInstalledObject)) return false;
        ItemInstalledObject.IstlObjType type = ItemInstalledObject.IstlObjType.getType(ItemUtil.getMetadata(stack));
        return type == ItemInstalledObject.IstlObjType.CONNECTOR_IN
                || type == ItemInstalledObject.IstlObjType.CONNECTOR_OUT;
    }

    public static boolean isInsulatorItem(ItemStack stack) {
        if (stack.isEmpty()) return false;
        if (!(stack.getItem() instanceof ItemInstalledObject)) return false;
        return ItemInstalledObject.IstlObjType.getType(ItemUtil.getMetadata(stack))
                == ItemInstalledObject.IstlObjType.INSULATOR;
    }

    public static boolean isWireItem(ItemStack stack) {
        if (stack.isEmpty()) return false;
        return stack.getItem() instanceof ItemWire;
    }

    public static boolean isCrossingItem(ItemStack stack) {
        if (stack.isEmpty()) return false;
        if (!(stack.getItem() instanceof ItemInstalledObject)) return false;
        return ItemInstalledObject.IstlObjType.getType(ItemUtil.getMetadata(stack))
                == ItemInstalledObject.IstlObjType.CROSSING;
    }

    public static boolean isLightItem(ItemStack stack) {
        if (stack.isEmpty()) return false;
        if (!(stack.getItem() instanceof ItemInstalledObject)) return false;
        return ItemInstalledObject.IstlObjType.getType(ItemUtil.getMetadata(stack))
                == ItemInstalledObject.IstlObjType.LIGHT;
    }

    public static boolean isMiniatureItem(ItemStack stack) {
        if (stack.isEmpty()) return false;
        return stack.getItem() instanceof ItemMiniature;
    }

    public static boolean isItemBlockTrainModel(ItemStack stack) {
        if (stack.isEmpty()) return false;
        return stack.getItem() instanceof jp.apple.appleextended.item.ItemBlockTrainModel;
    }
}
