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
