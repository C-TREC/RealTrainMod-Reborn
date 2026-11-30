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

package jp.apple.appleextended.compat;

import jp.ngt.rtm.RTMResource;
import jp.ngt.rtm.block.tileentity.TileEntityMachineBase;
import jp.ngt.rtm.entity.train.EntityTrainBase;
import jp.ngt.rtm.entity.train.parts.EntityCargoWithModel;
import jp.ngt.rtm.modelpack.IResourceSelector;
import jp.ngt.rtm.modelpack.ModelPackManager;
import jp.ngt.rtm.modelpack.ResourceType;
import jp.ngt.rtm.modelpack.modelset.ResourceSet;
import jp.ngt.rtm.modelpack.state.ResourceState;
import jp.ngt.rtm.modelpack.state.ResourceStateRail;
import jp.ngt.rtm.rail.TileEntityLargeRailCore;
import dev.architectury.platform.Platform;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.world.entity.Entity;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Map;

/**
 * ReplayMod compatibility: while a replay plays, the model names saved in the recorded entity / tile entity data are
 * put into the client's model map (the server's model list is not there), and trains / cargo carry their model name in
 * an extra synced data entry (only registered when ReplayMod is loaded) so the replay shows the right models.
 * port:
 * <ul>
 * <li>Loader.isModLoaded("replaymod") -> Fabric's; ReplayModReplay.instance.getReplayHandler() through reflection on
 *     ReplayMod's own class / member names (not Minecraft names: stable in production; no compile dependency).</li>
 * <li>The two DataParameters are declared in EntityTrainBase / EntityCargoWithModel (REPLAY_SYNC_MODEL): 1.20 numbers
 *     synced data per class at class initialisation, and creating them here (1.12) could hand out ids already used by
 *     a superclass that was not initialised yet. They are still only registered when ReplayMod is loaded.</li>
 * </ul>
 * Not tested with ReplayMod itself (no ReplayMod jar in the dev environment); without it every method returns at once.
 */
public class ReplaySyncManager {
    private static boolean isReplayModLoaded = false;
    private static boolean checked = false;
    private static Field replayInstance;
    private static Method getReplayHandler;

    public static void init() {
        if (!checked) {
            isReplayModLoaded = Platform.isModLoaded("replaymod");
            checked = true;
            if (isReplayModLoaded) {
                try {
                    Class<?> c = Class.forName("com.replaymod.replay.ReplayModReplay");
                    replayInstance = c.getField("instance");
                    getReplayHandler = c.getMethod("getReplayHandler");
                } catch (Throwable e) {
                    jp.ngt.rtm.RTMCore.LOGGER.warn("[AppleExtended] ReplayMod found but its API was not: {}", e.toString());
                }
            }
        }
    }

    public static boolean isReplayActive() {
        if (!isReplayModLoaded) return false;
        try {
            return getReplayHandler.invoke(replayInstance.get(null)) != null;
        } catch (Throwable e) {
            return false;
        }
    }

    private static EntityDataAccessor<String> key(Entity entity) {
        return (entity instanceof EntityTrainBase) ? EntityTrainBase.REPLAY_SYNC_MODEL :
                (entity instanceof EntityCargoWithModel) ? EntityCargoWithModel.REPLAY_SYNC_MODEL : null;
    }

    public static void registerData(Entity entity) {
        if (!isReplayModLoaded) return;
        EntityDataAccessor<String> key = key(entity);
        if (key != null) {
            entity.getEntityData().define(key, "");
        }
    }

    public static void patchMetadata(Entity entity, CompoundTag nbt) {
        if (!isReplayActive()) return;

        if (entity instanceof EntityTrainBase && nbt.contains("FormationEntry")) {
            CompoundTag formationTag = nbt.getCompound("FormationEntry");
            formationTag.putLong("FormationId", entity.getId() + 2000000L);
            formationTag.putByte("EntryPos", (byte) 0);
        }

        if (entity instanceof IResourceSelector && nbt.contains("State")) {
            CompoundTag stateTag = nbt.getCompound("State");
            String nbtModelName = stateTag.getString("ResourceName");
            if (isValidName(nbtModelName)) {
                forceRegisterModelToSmpMap(((IResourceSelector<?>) entity).getResourceState().type, nbtModelName);
            }
        }
    }

    @SuppressWarnings({"rawtypes"})
    public static void syncModel(Entity entity, boolean isUpdateResourceState) {
        if (!isReplayModLoaded) return;

        EntityDataAccessor<String> key = key(entity);
        if (key == null || !(entity instanceof IResourceSelector)) return;

        IResourceSelector selector = (IResourceSelector) entity;
        ResourceState state = selector.getResourceState();

        if (entity.level().isClientSide) {
            String serverModelName = entity.getEntityData().get(key);
            if (isValidName(serverModelName)) {
                if (isReplayActive()) {
                    forceRegisterModelToSmpMap(state.type, serverModelName);
                }
                String currentModelName = state.getResourceName();
                if (!serverModelName.equals(currentModelName) || state.getResourceSet().isDummy()) {
                    state.setResourceName(serverModelName);
                    selector.updateResourceState();
                }
            }
        } else {
            if (isUpdateResourceState) {
                String name = state.getResourceName();
                if (isValidName(name)) {
                    entity.getEntityData().set(key, name);
                }
            }
        }
    }

    private static boolean isValidName(String name) {
        return name != null && !name.isEmpty() && !"no_name".equals(name) && !"default".equals(name);
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    private static void forceRegisterModelToSmpMap(ResourceType type, String modelName) {
        if (!isValidName(modelName)) return;

        ModelPackManager mng = ModelPackManager.INSTANCE;
        ResourceType targetType = (type.parent != null) ? type.parent : type;

        Map<String, ResourceSet> smpMap = mng.smpModelSetMap.get(targetType);
        if (smpMap != null && !smpMap.containsKey(modelName)) {
            Map<String, ResourceSet> allMap = mng.allModelSetMap.get(targetType);
            if (allMap != null) {
                ResourceSet localSet = allMap.get(modelName);
                if (localSet != null) {
                    smpMap.put(modelName, localSet);
                }
            }
        }
    }

    public static void patchRailMetadata(TileEntityLargeRailCore tile, CompoundTag nbt) {
        if (!isReplayActive()) return;

        if (nbt.contains("State")) {
            String modelName = nbt.getCompound("State").getString("ResourceName");
            if (isValidName(modelName)) {
                forceRegisterModelToSmpMap(RTMResource.RAIL, modelName);
            }
        }
    }

    public static void checkRailModel(TileEntityLargeRailCore tile) {
        if (!isReplayActive()) return;

        ResourceStateRail state = tile.getResourceState();

        if (state.getResourceSet().isDummy()) {
            String name = state.getResourceName();
            if (isValidName(name)) {
                forceRegisterModelToSmpMap(state.type, name);

                state.setResourceName(name);
                tile.shouldRerenderRail = true;
                tile.shouldRerenderBlock = true;
            }
        }
    }

    public static void patchResourceSelectorMetadata(IResourceSelector<?> selector, CompoundTag nbt) {
        if (!isReplayActive()) return;

        CompoundTag stateTag = nbt.contains("State") ? nbt.getCompound("State") :
                (nbt.contains("Property") ? nbt.getCompound("Property") : null);

        if (stateTag != null && stateTag.contains("ResourceName")) {
            String modelName = stateTag.getString("ResourceName");
            if (isValidName(modelName)) {
                forceRegisterModelToSmpMap(selector.getResourceState().type, modelName);
            }
        }
    }

    public static void checkModelSync(IResourceSelector<?> selector) {
        if (!isReplayActive()) return;

        ResourceState<?> state = selector.getResourceState();
        if (state.getResourceSet().isDummy()) {
            String name = state.getResourceName();
            if (isValidName(name)) {
                forceRegisterModelToSmpMap(state.type, name);
                state.setResourceName(name);
                if (selector instanceof TileEntityMachineBase) {
                }
            }
        }
    }
}
