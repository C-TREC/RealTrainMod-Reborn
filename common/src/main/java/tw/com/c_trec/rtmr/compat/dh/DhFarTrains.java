package tw.com.c_trec.rtmr.compat.dh;

import com.seibel.distanthorizons.api.DhApi;
import com.seibel.distanthorizons.api.enums.rendering.EDhApiBlockMaterial;
import com.seibel.distanthorizons.api.interfaces.render.IDhApiCustomRenderRegister;
import com.seibel.distanthorizons.api.interfaces.render.IDhApiRenderableBoxGroup;
import com.seibel.distanthorizons.api.interfaces.world.IDhApiLevelWrapper;
import com.seibel.distanthorizons.api.objects.math.DhApiVec3d;
import com.seibel.distanthorizons.api.objects.render.DhApiRenderableBox;
import jp.ngt.rtm.RTMCore;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import tw.com.c_trec.rtmr.compat.dh.FarModelCapture.Box;

import java.awt.Color;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** The Distant Horizons side of {@link FarTrains}: one group of DH boxes per car shown, moved with it. */
@Environment(EnvType.CLIENT)
final class DhFarTrains {
    private record Shown(IDhApiRenderableBoxGroup group, String key, IDhApiLevelWrapper level) {
    }

    private static final Map<Integer, Shown> SHOWN = new HashMap<>();
    private static boolean errorLogged;

    private DhFarTrains() {
    }

    static void show(int id, String key, List<Box> boxes, double x, double y, double z) {
        try {
            IDhApiLevelWrapper w = DhFarModels.levelWrapper();
            if (w == null || DhApi.Delayed.customRenderObjectFactory == null) return;
            Shown s = SHOWN.get(id);
            if (s != null && (!s.key.equals(key) || s.level != w)) {
                s.level.getRenderRegister().remove(s.group.getId());
                SHOWN.remove(id);
                s = null;
            }
            if (s == null) {
                List<DhApiRenderableBox> list = new ArrayList<>(boxes.size());
                for (Box b : boxes) {
                    list.add(new DhApiRenderableBox(new DhApiVec3d(b.x0(), b.y0(), b.z0()), new DhApiVec3d(b.x1(), b.y1(), b.z1()),
                            new Color(b.argb(), false), EDhApiBlockMaterial.METAL));
                }
                IDhApiRenderableBoxGroup g = DhApi.Delayed.customRenderObjectFactory.createRelativePositionedGroup("rtm:far_train", new DhApiVec3d(x, y, z), list);
                g.setSkyLight(15);
                g.setBlockLight(0);
                w.getRenderRegister().add(g);
                SHOWN.put(id, new Shown(g, key, w));
            } else {
                s.group.setOriginBlockPos(new DhApiVec3d(x, y, z));
            }
        } catch (LinkageError | RuntimeException e) {
            if (!errorLogged) {
                errorLogged = true;
                RTMCore.LOGGER.warn("[RTM] far view: a car could not be given to Distant Horizons (reported once)", e);
            }
        }
    }

    /** cars no longer shown are taken away */
    static void keepOnly(Set<Integer> ids) {
        for (Iterator<Map.Entry<Integer, Shown>> it = SHOWN.entrySet().iterator(); it.hasNext(); ) {
            Map.Entry<Integer, Shown> e = it.next();
            if (ids.contains(e.getKey())) continue;
            try {
                // no register: DH has already unloaded the level, and the car's group with it
                IDhApiCustomRenderRegister r = e.getValue().level.getRenderRegister();
                if (r != null) r.remove(e.getValue().group.getId());
            } catch (LinkageError | RuntimeException ex) {
                if (!errorLogged) {
                    errorLogged = true;
                    RTMCore.LOGGER.warn("[RTM] far view: a car could not be taken out of Distant Horizons (reported once)", ex);
                }
            }
            it.remove();
        }
    }

    static void clear() {
        keepOnly(Set.of());
    }
}
