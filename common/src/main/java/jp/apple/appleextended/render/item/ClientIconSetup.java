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

package jp.apple.appleextended.render.item;

import jp.ngt.rtm.item.ItemWithModel;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import tw.com.c_trec.rtmr.platform.client.RtmClientPlatform;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.Item;

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Set;

/**
 * 1.12: every ItemWithModel (its constructor, client side) got the custom icon TileEntityItemStackRenderer.
 * port: Fabric registers built-in item renderers per item after registration, so {@link #applyAll()} (client init,
 * after every mod's main entrypoint registered its items) gives every registered ItemWithModel the renderer.
 */
@Environment(EnvType.CLIENT)
public class ClientIconSetup {
    static final Set<Item> ITEMS = Collections.newSetFromMap(new IdentityHashMap<>());

    public static void apply(Item item) {
        if (ITEMS.add(item)) {
            RtmClientPlatform.registerItemRenderer(item, CustomIconItemStackRenderer.INSTANCE);
        }
    }

    public static void applyAll() {
        for (Item item : BuiltInRegistries.ITEM) {
            if (item instanceof ItemWithModel) {
                apply(item);
            }
        }
    }
}
