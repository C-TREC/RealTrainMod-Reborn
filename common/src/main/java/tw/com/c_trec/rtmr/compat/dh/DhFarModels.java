package tw.com.c_trec.rtmr.compat.dh;

import com.seibel.distanthorizons.api.DhApi;
import com.seibel.distanthorizons.api.enums.rendering.EDhApiBlockMaterial;
import com.seibel.distanthorizons.api.interfaces.render.IDhApiCustomRenderRegister;
import com.seibel.distanthorizons.api.interfaces.render.IDhApiRenderableBoxGroup;
import com.seibel.distanthorizons.api.interfaces.world.IDhApiLevelWrapper;
import com.seibel.distanthorizons.api.objects.math.DhApiVec3d;
import com.seibel.distanthorizons.api.objects.render.DhApiRenderableBox;
import jp.ngt.rtm.RTMConfig;
import jp.ngt.rtm.RTMCore;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.world.level.ChunkPos;
import tw.com.c_trec.rtmr.compat.dh.FarModelCapture.Box;

import java.awt.Color;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The Distant Horizons side of {@link FarModels}: one group of DH boxes per chunk, shown only while the chunk is beyond
 * the normal render distance (nearer, the real models are drawn). Only loaded with Distant Horizons installed.
 */
@Environment(EnvType.CLIENT)
final class DhFarModels {
    private static final String ID = "rtm:far_models";
    private static final Map<Long, IDhApiRenderableBoxGroup> GROUPS = new HashMap<>();
    private static IDhApiLevelWrapper wrapper;
    private static Object wrapperOf;
    /** DH's wrapper of the level it draws now (DhApiBeforeRenderSetupEvent; in single player the world proxy lists the server levels) */
    static volatile IDhApiLevelWrapper rendered;
    /** chunks changed before DH had a wrapper of the client level */
    private static final Map<Long, List<Box>> PENDING = new HashMap<>();
    private static boolean errorLogged;

    private DhFarModels() {
    }

    /** DH's wrapper of the client level, null before DH has it (also for FarTrains) */
    static IDhApiLevelWrapper levelWrapper() {
        return wrapper();
    }

    /** DH's wrapper of the client level, null before DH has it */
    private static IDhApiLevelWrapper wrapper() {
        Minecraft mc = Minecraft.getInstance();
        if (wrapper != null && wrapperOf == mc.level) return wrapper;
        wrapper = null;
        IDhApiLevelWrapper r = rendered;
        if (r != null && r.getWrappedMcObject() == mc.level) {
            wrapper = r;
            wrapperOf = mc.level;
            return r;
        }
        if (DhApi.Delayed.worldProxy == null || !DhApi.Delayed.worldProxy.worldLoaded()) return null;
        for (IDhApiLevelWrapper w : DhApi.Delayed.worldProxy.getAllLoadedLevelWrappers()) {
            if (w.getWrappedMcObject() == mc.level) {
                wrapper = w;
                wrapperOf = mc.level;
                break;
            }
        }
        return wrapper;
    }

    static void chunkChanged(long chunk, List<Box> boxes) {
        try {
            IDhApiLevelWrapper w = wrapper();
            if (w == null || DhApi.Delayed.customRenderObjectFactory == null) {
                PENDING.put(chunk, boxes); // given when DH draws this level
                return;
            }
            IDhApiRenderableBoxGroup old = GROUPS.remove(chunk);
            if (old != null) w.getRenderRegister().remove(old.getId());
            if (boxes.isEmpty()) return;
            List<DhApiRenderableBox> list = new ArrayList<>(boxes.size());
            for (Box b : boxes) {
                list.add(new DhApiRenderableBox(new DhApiVec3d(b.x0(), b.y0(), b.z0()), new DhApiVec3d(b.x1(), b.y1(), b.z1()),
                        new Color(b.argb(), false), EDhApiBlockMaterial.STONE));
            }
            IDhApiRenderableBoxGroup g = DhApi.Delayed.customRenderObjectFactory.createRelativePositionedGroup(ID,
                    new DhApiVec3d(ChunkPos.getX(chunk) << 4, 0, ChunkPos.getZ(chunk) << 4), list);
            g.setActive(false);
            g.setSkyLight(15);
            g.setBlockLight(0);
            w.getRenderRegister().add(g);
            GROUPS.put(chunk, g);
        } catch (LinkageError | RuntimeException e) {
            if (!errorLogged) {
                errorLogged = true;
                RTMCore.LOGGER.warn("[RTM] far view: models could not be given to Distant Horizons (reported once)", e);
            }
        }
    }

    /** each chunk's group shows from the last ring of the normal render distance on (see FarMeshes#draw) */
    static void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (!PENDING.isEmpty() && wrapper() != null) {
            Map<Long, List<Box>> p = new HashMap<>(PENDING);
            PENDING.clear();
            p.forEach(DhFarModels::chunkChanged);
        }
        if (GROUPS.isEmpty() || mc.player == null) return;
        boolean on = RTMConfig.distantHorizonsFarView;
        int r = mc.options.getEffectiveRenderDistance();
        int px = mc.player.chunkPosition().x, pz = mc.player.chunkPosition().z;
        for (Map.Entry<Long, IDhApiRenderableBoxGroup> e : GROUPS.entrySet()) {
            int d = Math.max(Math.abs(ChunkPos.getX(e.getKey()) - px), Math.abs(ChunkPos.getZ(e.getKey()) - pz));
            // nearer than the render distance the real models; where FarMeshes draws the chunk, its triangles
            boolean active = on && d >= r && !FarMeshes.covers(e.getKey());
            if (e.getValue().isActive() != active) e.getValue().setActive(active);
        }
    }

    static void clear() {
        IDhApiLevelWrapper w = wrapper;
        for (IDhApiRenderableBoxGroup g : GROUPS.values()) {
            try {
                // no register: DH has already unloaded the level, and its groups with it
                IDhApiCustomRenderRegister r = w == null ? null : w.getRenderRegister();
                if (r != null) r.remove(g.getId());
            } catch (LinkageError | RuntimeException e) {
                if (!errorLogged) {
                    errorLogged = true;
                    RTMCore.LOGGER.warn("[RTM] far view: models could not be taken out of Distant Horizons (reported once)", e);
                }
            }
        }
        GROUPS.clear();
        PENDING.clear();
        wrapper = null;
        wrapperOf = null;
    }
}
