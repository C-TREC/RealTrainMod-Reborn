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

package jp.ngt.rtm.modelpack.modelset;

import com.anatawa12.fixRtm.rtm.modelpack.ModelState;
import jp.ngt.rtm.modelpack.cfg.ResourceConfig;
import jp.ngt.rtm.modelpack.state.DataFormatter;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;

public abstract class ResourceSet<T extends ResourceConfig> {
    protected final T cfg;
    public final DataFormatter dataFormatter;
    private boolean isDummySet;

    public byte[] md5;
    public ModelState state = ModelState.INITIALIZED;
    /**
     * port (pack manager): {@link jp.ngt.rtm.modelpack.ModelPackManager#generation} of the load that registered this
     * set (0 = start-up). Dummy sets (never registered) keep 0; a ResourceState re-resolves dummies anyway.
     */
    public int packGeneration;
    /**
     * port (memory, lazy model construct option): {@link tw.com.c_trec.rtmr.modelpack.LazyConstruct} READY (0, the
     * only state without the option), PENDING (not constructed yet), CONSTRUCTING, FAILED
     */
    public volatile byte lazyState;

    public ResourceSet() {
        this.cfg = this.getDummyConfig();
        this.dataFormatter = new DataFormatter(this.cfg);
        this.isDummySet = true;
    }

    public ResourceSet(T par1) {
        this.cfg = par1;
        this.dataFormatter = new DataFormatter(this.cfg);
        this.isDummySet = false;
    }

    public void constructOnServer() {
    }

    @Environment(EnvType.CLIENT)
    public void constructOnClient() {
    }

    @Environment(EnvType.CLIENT)
    public void finishConstruct() {
    }

    public T getConfig() {
        return this.cfg;
    }

    public abstract T getDummyConfig();

    public boolean isDummy() {
        return this.isDummySet;
    }
}