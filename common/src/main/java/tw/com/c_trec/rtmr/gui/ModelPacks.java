package tw.com.c_trec.rtmr.gui;

import com.anatawa12.fixRtm.io.FIXFileLoader;
import com.anatawa12.fixRtm.io.FIXModelPack;
import jp.ngt.rtm.modelpack.modelset.ResourceSet;
import tw.com.c_trec.rtmr.fixrtm.io.BuiltinModelPack;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.util.Mth;

import java.io.File;

/** Model screens: which pack a model comes from, as the model lists show it */
@Environment(EnvType.CLIENT)
public final class ModelPacks {
    private ModelPacks() {
    }

    /** the file name of the pack holding the model's config ("RTM built-in" for RTM's own, the config's folder for one outside every pack) */
    public static String packName(ResourceSet<?> set) {
        File src = set.getConfig() == null ? null : set.getConfig().file;
        if (src == null) return "?";
        String path = src.getAbsolutePath();
        for (FIXModelPack p : FIXFileLoader.INSTANCE.getAllModelPacks()) {
            String r = p.getFile().getAbsolutePath();
            if (path.startsWith(r) && path.length() > r.length()) {
                // RTM's own models come from the mod jar, whose file name says nothing to a player
                if (p instanceof BuiltinModelPack b && b.isRtm()) return I18n.get("rtmr.model_list.builtin");
                return p.getFile().getName();
            }
        }
        File parent = src.getParentFile();
        return parent == null ? src.getName() : parent.getName();
    }

    /** a colour for the pack's mark, the same for a name every time */
    public static int packColor(String name) {
        float hue = (name.hashCode() & 0xFFFF) / 65536.0F;
        return Mth.hsvToRgb(hue, 0.55F, 0.75F);
    }
}
