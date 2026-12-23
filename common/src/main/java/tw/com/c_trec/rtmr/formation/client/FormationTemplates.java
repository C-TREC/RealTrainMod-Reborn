package tw.com.c_trec.rtmr.formation.client;

import jp.ngt.rtm.RTMCore;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.Tag;
import tw.com.c_trec.rtmr.formation.FormationPlan;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/**
 * Formation tool, client side: the player's own formation templates, kept on this computer
 * (config/rtm_formation_templates.dat) so they work in every world and on every server. Newest first.
 */
@Environment(EnvType.CLIENT)
public final class FormationTemplates {
    public record Template(String name, FormationPlan plan) {
    }

    private static List<Template> templates;

    private FormationTemplates() {
    }

    private static File file() {
        return new File(new File(Minecraft.getInstance().gameDirectory, "config"), "rtm_formation_templates.dat");
    }

    public static List<Template> all() {
        if (templates == null) load();
        return templates;
    }

    private static void load() {
        templates = new ArrayList<>();
        File f = file();
        if (!f.isFile()) return;
        try {
            CompoundTag root = NbtIo.readCompressed(f);
            ListTag list = root.getList("Templates", Tag.TAG_COMPOUND);
            for (int i = 0; i < list.size(); ++i) {
                CompoundTag t = list.getCompound(i);
                FormationPlan plan = FormationPlan.read(t.getCompound("Plan"));
                if (!plan.cars.isEmpty()) templates.add(new Template(t.getString("Name"), plan));
            }
        } catch (IOException | RuntimeException e) {
            RTMCore.LOGGER.warn("[formation] could not read {}: {}", f, e.toString());
        }
    }

    private static void save() {
        File f = file();
        try {
            f.getParentFile().mkdirs();
            CompoundTag root = new CompoundTag();
            ListTag list = new ListTag();
            for (Template t : all()) {
                CompoundTag c = new CompoundTag();
                c.putString("Name", t.name());
                c.put("Plan", t.plan().write());
                list.add(c);
            }
            root.put("Templates", list);
            File tmp = new File(f.getPath() + ".tmp");
            NbtIo.writeCompressed(root, tmp);
            if (f.exists() && !f.delete()) throw new IOException("cannot replace " + f);
            if (!tmp.renameTo(f)) throw new IOException("cannot rename " + tmp);
        } catch (IOException | RuntimeException e) {
            RTMCore.LOGGER.warn("[formation] could not write {}: {}", f, e.toString());
        }
    }

    /** saves {@code plan} as {@code name}, replacing a template of the same name; the newest is first */
    public static void put(String name, FormationPlan plan) {
        List<Template> list = all();
        list.removeIf(t -> t.name().equals(name));
        list.add(0, new Template(name, plan.copy()));
        save();
    }

    public static void remove(String name) {
        if (all().removeIf(t -> t.name().equals(name))) save();
    }

    public static boolean exists(String name) {
        for (Template t : all()) if (t.name().equals(name)) return true;
        return false;
    }
}
