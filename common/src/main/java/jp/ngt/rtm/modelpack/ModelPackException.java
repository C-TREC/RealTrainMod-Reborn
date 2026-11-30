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

package jp.ngt.rtm.modelpack;

import org.jetbrains.annotations.Nullable;

public class ModelPackException extends RuntimeException {
    public ModelPackException(String message, String fileName, @Nullable Throwable cause) {
        super(message + " (" + fileName + ")", cause);
    }

    public ModelPackException(String message, String fileName) {
        this(message, fileName, null);
    }
}