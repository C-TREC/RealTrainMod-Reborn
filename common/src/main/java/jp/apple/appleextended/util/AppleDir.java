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

package jp.apple.appleextended.util;

import java.io.File;

public class AppleDir {

    public static File appleLibDir;

    public static void init(File mcRoot) {
        appleLibDir = new File(mcRoot, "AppleLib");
        // port: the folder is created by the block change logger when it starts (1.12: always)
    }
}
