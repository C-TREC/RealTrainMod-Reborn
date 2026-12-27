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

package jp.ngt.rtm.modelpack.state;

import com.anatawa12.fixRtm.rtm.HooksKt;
import jp.ngt.rtm.RTMCore;
import jp.ngt.rtm.entity.util.CollisionObj;
import jp.ngt.rtm.modelpack.ModelPackManager;
import jp.ngt.rtm.modelpack.ResourceType;
import jp.ngt.rtm.modelpack.modelset.ModelSetBase;
import jp.ngt.rtm.modelpack.modelset.ResourceSet;
import net.minecraft.world.entity.Entity;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.phys.AABB;

import org.jetbrains.annotations.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;

public class ResourceState<T extends ResourceSet> {
    public final ResourceType type;
    public final DataMap dataMap = new DataMap();
    public final List<String> exclusionParts = new ArrayList<>();

    public int version;
    private String name;
    private String modelName;
    private T modelSet;
    /** kept while this has the set, so that the set is not taken for unused (SetUse); null with an owner */
    private Object setHold;
    /** ModelPackManager#resolveEpoch when modelSet was looked up */
    private int resolvedEpoch;
    /**
     * modelSet is the dummy handed out while the real set is built in the background
     * (fixRTM's dummies are not isDummy()): looked up again on every call until the real set is there
     */
    private boolean lazyStandIn;
    public static final int NO_COLOR = 0xFFFFFF;
    public int color = NO_COLOR;
    /** a black that was chosen, not the 0 of a state saved without a colour */
    private static final String BLACK = "Black";
    /**
     * the world comes from 1.7.10, where KaizPatchX saved 0 for objects nobody had painted and its model scripts drew
     * 0 without a colour
     */
    public static volatile boolean zeroIsNoColor;
    /**
     * client: told the model set an object uses and the object when the set is looked up
     * ({@code ModelWarmup}); null on a dedicated server
     */
    public static BiConsumer<ResourceSet<?>, Object> onResolved;

    public ResourceState(ResourceType type, @Nullable Object entity) {
        this.type = type;
        this.modelName = type.defaultName;
        this.dataMap.setEntity(entity);
    }

    public void readFromNBT(CompoundTag nbt) {
        this.version = nbt.getInt("Version");
        this.setName(nbt.getString("Name"));
        this.setResourceName(nbt.getString("ResourceName"));
        this.color = nbt.getInt("Color");
        if (zeroIsNoColor && this.color == 0 && !nbt.getBoolean(BLACK)) this.color = NO_COLOR;
        this.getResourceSet();
        this.dataMap.readFromNBT(nbt.getCompound("DataMap"));
    }

    public CompoundTag writeToNBT() {
        CompoundTag nbt = new CompoundTag();
        nbt.putString("Name", this.getName());
        nbt.putInt("Version", RTMCore.BUILD_NO);
        nbt.putString("ResourceName", this.modelName);
        nbt.putInt("Color", this.color);
        if (this.color == 0) nbt.putBoolean(BLACK, true);
        nbt.put("DataMap", this.dataMap.writeToNBT());
        return nbt;
    }

    public String getName() {
        this.setName(this.name);
        return this.name;
    }

    public void setName(String par1) {
        if (par1 == null || par1.isEmpty()) {
            par1 = "no_name";
        }
        this.name = par1;
    }

    public String getArg() {
        return this.dataMap.getArg();
    }

    public void setArg(String par1, boolean overwrite) {
        this.dataMap.setArg(par1, overwrite);
    }

    public String getResourceName() {
        return this.modelName;
    }

    public void setResourceName(String par1) {
        if (!par1.isEmpty()) {
            this.modelName = par1;
            this.modelSet = null;
            this.setHold = null;
        }
    }

    public void setResourceToDefault() {
        this.setResourceName(this.type.defaultName);
    }

    public T getResourceSet() {
        return this.resolve(false);
    }

    /**
     * {@link #getResourceSet} for callers that keep the set (screens): a set still waiting to be constructed is
     * constructed now instead of giving the dummy set
     */
    public T getResourceSetNow() {
        return this.resolve(true);
    }

    /**
     * the set for reading its config only (results that are kept, such as the rail base block list): a set still
     * waiting to be constructed gives its own config, not the dummy's. Without the option the same as
     * {@link #getResourceSet}.
     */
    public T getConfigSet() {
        T set = this.resolve(false);
        if (this.lazyStandIn) {
            ResourceSet waiting = ModelPackManager.INSTANCE.getResourceSetUnconstructed(this.type, this.modelName);
            if (waiting != null) {
                return (T) waiting;
            }
        }
        return set;
    }

    private T resolve(boolean wait) {
        // after a pack reload or a new server model list (ModelPackManager#resolveEpoch changed) the set is looked up
        // again, so objects follow the new / removed sets; the model name itself is never changed here (a missing set
        // gives the dummy set and the name stays for when the pack comes back). Without a reload the generation never
        // changes.
        if (this.modelSet == null || this.modelSet.isDummy() || this.lazyStandIn || this.resolvedEpoch != ModelPackManager.INSTANCE.resolveEpoch) {
            this.resolvedEpoch = ModelPackManager.INSTANCE.resolveEpoch;
            // the client main thread does not wait for a set still to be constructed
            // (dummy meanwhile, looked up again on the next call); the server thread constructs it as before
            ResourceSet set = wait ? ModelPackManager.INSTANCE.getResourceSet(this.type, this.modelName)
                    : ModelPackManager.INSTANCE.getResourceSetNoWait(this.type, this.modelName, this.dataMap.getEntity());
            this.modelSet = (T) HooksKt.eraseNullForModelSet(set, this.type);
            this.setHold = null;
            ResourceSet waiting = ModelPackManager.INSTANCE.getResourceSetUnconstructed(this.type, this.modelName);
            this.lazyStandIn = waiting != null && waiting != this.modelSet;
            if (!this.modelSet.isDummy() && !this.lazyStandIn) {
                if (this.modelSet instanceof ModelSetBase<?> model) this.setHold = model.use.hold(this.dataMap.getEntity());
                this.modelSet.dataFormatter.initDataMap(this.dataMap);
                if (onResolved != null) onResolved.accept(this.modelSet, this.dataMap.getEntity());
            }
        }
        return this.modelSet;
    }

    public DataMap getDataMap() {
        this.getResourceSet();
        return this.dataMap;
    }

    /** whether {@link #applyCollison} would do anything now (the cached model set, no lookup) */
    public boolean hasCollisionObj() {
        return this.modelSet instanceof ModelSetBase && ((ModelSetBase<?>) this.modelSet).getCollisionObj() != null;
    }

    public void applyCollison(Entity target, Entity myself, AABB playerAABB, List<AABB> list) {
        if (this.modelSet instanceof ModelSetBase) {
            CollisionObj obj = ((ModelSetBase) this.modelSet).getCollisionObj();
            if (obj != null) {
                obj.applyCollison(target, myself, playerAABB, list, this.exclusionParts);
            }
        }
    }

    public void addExclusionParts(String... names) {
        for (String name : names) {
            if (!this.exclusionParts.contains(name)) {
                this.exclusionParts.add(name);
            }
        }
    }

    public void removeExclusionParts(String... names) {
        for (String name : names) {
            if (this.exclusionParts.contains(name)) {
                this.exclusionParts.remove(name);
            }
        }
    }
}