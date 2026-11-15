package jp.ngt.rtm.item;

import jp.ngt.ngtlib.item.ItemArgHolderBase.ItemArgHolder;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;

/** client half of 1.12 ItemWithModel#onItemRightClick: {@code Minecraft.displayGuiScreen(newGuiScreen(holder))} */
@Environment(EnvType.CLIENT)
final class ItemWithModelClient {
    private ItemWithModelClient() {
    }

    static void openGui(ItemWithModel<?> item, ItemArgHolder holder) {
        Minecraft.getInstance().setScreen(item.newGuiScreen(holder));
    }
}
