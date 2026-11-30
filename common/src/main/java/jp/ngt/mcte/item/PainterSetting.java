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

package jp.ngt.mcte.item;

import jp.ngt.ngtlib.block.BlockSet;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.item.ItemStack;
import net.minecraft.nbt.CompoundTag;

public class PainterSetting {
    /**
     * 埋め立てるブロック
     */
    public BlockSet fillBlock;
    /**
     * 上書きするブロック
     */
    public BlockSet rewriteBlock;
    /**
     * 埋め立てるかどうか
     */
    public boolean fill;
    /**
     * 上書きするかどうか
     */
    public boolean rewrite;
    /**
     * 0:ブロック表面, 1:空中
     */
    public byte drawMode;
    /**
     * 半径
     */
    public int size;

    protected PainterSetting() {
    }

    public static PainterSetting getPainterSettingFromItem(ItemStack stack) {
        PainterSetting setting = new PainterSetting();
        CompoundTag nbt = stack.getTag();//null
        if (nbt == null) {
            nbt = new CompoundTag();
            stack.setTag(nbt);
        }

        if (nbt.contains("fillBlock")) {
            setting.fillBlock = BlockSet.readFromNBT(nbt.getCompound("fillBlock"));
        } else {
            setting.fillBlock = new BlockSet(Blocks.AIR, 0);
        }

        if (nbt.contains("rewriteBlock")) {
            setting.rewriteBlock = BlockSet.readFromNBT(nbt.getCompound("rewriteBlock"));
        } else {
            setting.rewriteBlock = new BlockSet(Blocks.AIR, 0);
        }

        setting.fill = nbt.getBoolean("fill");
        setting.rewrite = nbt.getBoolean("rewrite");
        setting.drawMode = nbt.getByte("drawMode");
        setting.size = nbt.getInt("size");

        if (!setting.fill && !setting.rewrite) {
            setting.fill = true;
        }

        if (setting.size <= 0) {
            setting.size = 1;
        }
        return setting;
    }

    public void writePainterSettingToItem(ItemStack stack) {
        CompoundTag nbt = stack.getTag();
        if (nbt == null) {
            nbt = new CompoundTag();
            stack.setTag(nbt);
        }
        nbt.put("fillBlock", this.fillBlock.writeToNBT());
        nbt.put("rewriteBlock", this.rewriteBlock.writeToNBT());
        nbt.putBoolean("fill", this.fill);
        nbt.putBoolean("rewrite", this.rewrite);
        nbt.putByte("drawMode", this.drawMode);
        nbt.putInt("size", this.size);
    }
}