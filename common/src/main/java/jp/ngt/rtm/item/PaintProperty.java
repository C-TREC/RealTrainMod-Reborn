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

package jp.ngt.rtm.item;

import net.minecraft.world.item.ItemStack;
import net.minecraft.nbt.CompoundTag;

public class PaintProperty {
    public int color = 0xFFFFFF;
    public int alpha = 0xFF;
    public int radius = 1;
    public int type = 0;

    public static PaintProperty readFromNBT(CompoundTag nbt) {
        PaintProperty prop = new PaintProperty();
        prop.color = nbt.getInt("Color");
        prop.alpha = nbt.getInt("Alpha");
        prop.radius = nbt.getInt("Radius");
        prop.type = nbt.getInt("Type");
        return prop;
    }

    public void writeToNBT(CompoundTag nbt) {
        nbt.putInt("Color", this.color);
        nbt.putInt("Alpha", this.alpha);
        nbt.putInt("Radius", this.radius);
        nbt.putInt("Type", this.type);
    }

    public static PaintProperty getProperty(ItemStack stack) {
        if (stack.hasTag() && stack.getTag().contains("PaintProp")) {
            return readFromNBT(stack.getTag().getCompound("PaintProp"));
        }
        return new PaintProperty();
    }

    public void setProperty(ItemStack stack) {
        CompoundTag itemNBT = stack.hasTag() ? stack.getTag() : new CompoundTag();
        CompoundTag nbt = new CompoundTag();
        this.writeToNBT(nbt);
        itemNBT.put("PaintProp", nbt);
        stack.setTag(itemNBT);
    }

    public enum EnumPaintType {
        pen_circle(0, 0),
        pen_square(32, 0),
        brush(64, 0),
        eraser_circle(96, 0),
        eraser_square(128, 0);

        public final int iconU;
        public final int iconV;

        private EnumPaintType(int u, int v) {
            this.iconU = u;
            this.iconV = v;
        }
    }
}