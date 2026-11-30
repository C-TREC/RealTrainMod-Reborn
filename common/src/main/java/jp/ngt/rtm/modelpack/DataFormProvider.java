/*
 *
 *  * KaizPatchX
 *  *
 *  * Original code (c) 2021 Kaiz_JP and other contributors.
 *  * Modifications (c) 2026 C-TREC (RealTrainMod:Reborn): rewritten in Java and ported to Minecraft 1.20.1 (Fabric / Forge).
 *  *
 *  * This file is derived from KaizPatchX (RTM 1.7.10), which is licensed under the GNU Lesser General
 *  * Public License version 3 (with the Original RTM Author Exception).
 *  * See LICENSE.txt in the mod root for full license text.
 *
 *
 */

package jp.ngt.rtm.modelpack;

import jp.ngt.rtm.modelpack.cfg.DataFormConfig;
import org.jetbrains.annotations.Nullable;

/**
 * KaizPatchX behavior (user decision 2026-11-11): K {@code DataFormProvider} (Kotlin, extends K IModelSelector).
 * Here it extends the 1.12 {@link IResourceSelector} (raw, like the tile entities implementing it): K's
 * {@code provider.pos} is {@link IResourceSelector#getSelectorPos()}, {@code provider.modelName} is the resource name
 * of {@link IResourceSelector#getResourceState()}.
 */
@SuppressWarnings("rawtypes")
public interface DataFormProvider extends IResourceSelector {
    @Nullable
    DataFormConfig getDataFormConfig();

    String getDataFormPermission();
}
