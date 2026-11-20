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

package jp.apple.appleextended.arse.proxy;

import jp.apple.appleextended.arse.tileentity.TileEntitySounder;

/**
 * port: 1.12 registerModel(Item, meta) (ModelLoader.setCustomModelResourceLocation) is gone: 1.20 finds
 * assets/arse/models/item/&lt;name&gt;.json by the registry name.
 */
public class CommonProxy {
    public void preInit() {
    }

    public void openSounderGui(TileEntitySounder te) {
    }
}
