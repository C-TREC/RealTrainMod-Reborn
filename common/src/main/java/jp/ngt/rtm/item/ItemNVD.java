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

import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArmorMaterials;
import net.minecraft.world.item.Item;

/**
 * Night vision device: 1.12 ItemArmor(ArmorMaterial.IRON, renderIndex 2, HEAD).
 * 1.12 getArmorTexture ("rtm:textures/models/nvd_layer_1.png"): tw.com.c_trec.rtmr.client.RTMFirearmClient (Fabric ArmorRenderer);
 * the night vision view (overlay, entity tint): ClientProxy#getViewMode, GuiIngameCustom, NVDEntityRenderMixin.
 * (1.12 ItemNVD had no onArmorTick.)
 */
public class ItemNVD extends ArmorItem {
    public ItemNVD() {
        super(ArmorMaterials.IRON, ArmorItem.Type.HELMET, new Item.Properties());
    }
}
