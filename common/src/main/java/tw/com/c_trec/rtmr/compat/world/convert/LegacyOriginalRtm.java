package tw.com.c_trec.rtmr.compat.world.convert;

import jp.ngt.ngtlib.math.NGTMath;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Data only the original RTM 1.7.10 wrote, brought into the KaizPatchX form that {@link LegacyNbt} converts: poles
 * without a tile entity, pipes with an axis instead of a model, lamps told apart by their item metadata, slope rails,
 * and the rails of 1.7.10.24 and older. KaizPatchX upgrades each chunk when it loads it, so a world last saved by KaizPatchX still
 * has this data in every chunk that was not loaded since.
 */
final class LegacyOriginalRtm {
    static final String STRAIGHT_PIPE = "Pipe01";
    static final String BENT_PIPE = "Pipe01_Connectable";

    /** the KaizPatch part of an RTM version: "1.7.10.41_KaizPatch12", "1.7.10.41_KaizPatchX1.3.0", "1.7.10.41 KaizPatchX/1.10.3" */
    private static final Pattern KAIZ_PATCH = Pattern.compile("KaizPatch(X/?(\\d+)(?:\\.(\\d+))?)?");
    /** KaizPatchX 1.4 gave the installed object items the numbers of 1.12 */
    private static final int NEW_ITEMS_MAJOR = 1, NEW_ITEMS_MINOR = 4;

    /**
     * The base blocks of a slope rail all lie at the height of its start. A rail finds its blocks from samples a quarter
     * of a block apart, and one of 16 blocks that rises by exactly one reaches the next height where its last block
     * begins: it would look for that block one too high. So the end is this much lower and further, which makes the
     * first sample of the last block fall inside it and just below the next height.
     */
    private static final double SLOPE_END_LOWER = 1.0E-3D, SLOPE_END_FURTHER = 2.0E-6D;

    private LegacyOriginalRtm() {
    }

    // ------------------------------------------------------------------ poles

    /** the tile entity an original linePole / framework block has in later versions (its model follows from the metadata), null for other blocks */
    static CompoundTag poleTile(String blockName, int x, int y, int z) {
        String path = LegacyIds.path(blockName);
        if (!path.equals("linePole") && !path.equals("framework")) return null;
        CompoundTag t = new CompoundTag();
        t.putString("id", "TEPole");
        t.putInt("x", x);
        t.putInt("y", y);
        t.putInt("z", z);
        return t;
    }

    // ------------------------------------------------------------------ pipes

    /** model of an original pipe, block or item: metadata 0 is the straight pipe, the others join their neighbours */
    static String pipeModel(int meta) {
        return meta == 0 ? STRAIGHT_PIPE : BENT_PIPE;
    }

    /** the original pipe's axis "dir" (0 x, 1 y, 2 z) as the side it is attached to */
    static void pipeDirection(CompoundTag t, int meta) {
        if (!t.contains("dir")) return;
        int side = switch (t.getByte("dir")) {
            case 0 -> 4;
            case 2 -> 2;
            default -> 0;
        };
        if (meta != 0) side = bentPipeSide(t.getByteArray("connection"), side);
        t.putByte("AttachedSide", (byte) side);
        t.remove("dir");
    }

    /**
     * The bent pipe's model always draws an arm away from the attached side, the original only drew arms towards
     * neighbours: the arm goes to a solid block (1), on the pipe's axis if there is one, else to a joined pipe or
     * slot (2, 3).
     */
    private static int bentPipeSide(byte[] connection, int axisSide) {
        if (connection.length < 6) return axisSide;
        if (connection[axisSide ^ 1] == 1) return axisSide;
        if (connection[axisSide] == 1) return axisSide ^ 1;
        for (int i = 0; i < 6; i++) if (connection[i] == 1) return i ^ 1;
        for (int i = 0; i < 6; i++) if (connection[i] >= 2) return i ^ 1;
        return axisSide;
    }

    // ------------------------------------------------------------------ installed object items

    /** whether an RTM version (LegacyWorld's list "RTM 1.7.10.41 KaizPatchX/1.10.3, ...") still has the original item numbers */
    static boolean originalItems(String rtmVersion) {
        if (!rtmVersion.contains("RTM 1.7.10")) return false;
        Matcher m = KAIZ_PATCH.matcher(rtmVersion);
        if (!m.find() || m.group(1) == null) return true;
        int major = Integer.parseInt(m.group(2));
        int minor = m.group(3) == null ? 0 : Integer.parseInt(m.group(3));
        return major < NEW_ITEMS_MAJOR || major == NEW_ITEMS_MAJOR && minor < NEW_ITEMS_MINOR;
    }

    /**
     * The lamp model of an original installedObject item, null when it is no lamp. KaizPatchX has a plant (1) and a pipe
     * (4) there and nothing at 2, so the broken lamp is certain in every world.
     */
    static String lampModel(int damage, LegacyWorld w) {
        return switch (damage) {
            case 1 -> w.hasOriginalItems() ? "Fluorescent01" : null;
            case 2 -> "Fluorescent01Broken";
            case 4 -> w.hasOriginalItems() ? "FluorescentCovered01" : null;
            default -> null;
        };
    }

    // ------------------------------------------------------------------ rails

    /** a rail core of 1.7.10.24 and older: the model from "railShape" and the block, the ends from single coordinates */
    static void rail(CompoundTag t, String key, String blockPath) {
        if (!t.contains("Property", Tag.TAG_COMPOUND) && !t.contains("State", Tag.TAG_COMPOUND)) {
            t.put("Property", railProperty(t.getByte("railShape"), railTexture(blockPath)));
        }
        if (key.equals("terailswitchcore")) {
            if (!t.contains("Size")) switchEnds(t);
        } else if (key.equals("terailcore") && !t.contains("StartRP") && t.contains("startDir")) {
            t.put("StartRP", railEnd(t.getInt("spX"), t.getInt("spY"), t.getInt("spZ"), t.getByte("startDir"), false));
            t.put("EndRP", railEnd(t.getInt("epX"), t.getInt("epY"), t.getInt("epZ"), t.getByte("endDir"), false));
        }
    }

    /**
     * A rail laid with the slope marker: straight, 16, 8, 4 or 2 blocks long, one block higher at its end. Both ends
     * were saved at the height of the start, which only the slope rail itself knew how to read.
     */
    static void slopeRail(CompoundTag t) {
        t.remove("slopeType");
        CompoundTag end = t.getCompound("EndRP");
        int[] start = t.getCompound("StartRP").getIntArray("BlockPos"), pos = end.getIntArray("BlockPos");
        if (start.length != 3 || pos.length != 3) return;
        end.putIntArray("BlockPos", new int[]{pos[0], pos[1] + 1, pos[2]});
        end.putDouble("OffsetX", Integer.signum(pos[0] - start[0]) * SLOPE_END_FURTHER);
        end.putDouble("OffsetY", -SLOPE_END_LOWER);
        end.putDouble("OffsetZ", Integer.signum(pos[2] - start[2]) * SLOPE_END_FURTHER);
    }

    private static void switchEnds(CompoundTag t) {
        int count = t.getByte("type") == 0 ? 3 : 4;
        int[] x = t.getIntArray("epX"), y = t.getIntArray("epY"), z = t.getIntArray("epZ");
        byte[] dir = t.getByteArray("endDir");
        if (x.length < count || y.length < count || z.length < count || dir.length < count) return;
        t.putByte("Size", (byte) count);
        for (int i = 0; i < count; i++) t.put("RP" + i, railEnd(x[i], y[i], z[i], dir[i], t.getBoolean("switch" + (i + 1))));
    }

    private static CompoundTag railEnd(int x, int y, int z, byte dir, boolean branch) {
        CompoundTag t = new CompoundTag();
        t.putIntArray("BlockPos", new int[]{x, y, z});
        t.putByte("Direction", dir);
        t.putFloat("A_Direction", NGTMath.wrapAngle(dir * 45.0F));
        t.putFloat("A_Length", -1.0F); // the default length for the distance between the ends
        t.putByte("SwitchType", (byte) (branch ? 1 : 0));
        return t;
    }

    /** the texture number in a rail block's name ("LRCore_3"); the blocks without a number have 2 */
    private static int railTexture(String blockPath) {
        int i = blockPath.startsWith("LR") ? blockPath.indexOf('_') : -1;
        return i < 0 ? 2 : Integer.parseInt(blockPath.substring(i + 1));
    }

    private static CompoundTag railProperty(int shape, int texture) {
        CompoundTag t = new CompoundTag();
        t.putString("RailModel", railModel(shape, texture));
        t.putString("BlockName", switch (texture) {
            case 0, 1 -> "minecraft:air";
            case 3 -> "minecraft:stone";
            case 4 -> "minecraft:snow";
            case 5 -> "minecraft:wool";
            default -> "minecraft:gravel";
        });
        t.putInt("BlockMetadata", texture == 5 ? 7 : 0);
        t.putFloat("BlockHeight", texture == 4 ? 0.24375F : 0.0625F);
        return t;
    }

    private static String railModel(int shape, int texture) {
        if (texture == 5) return (shape & 1) == 0 ? "1067mm_Tram" : "1435mm_Tram";
        if (texture == 0) {
            return switch (shape) {
                case 0 -> "Monorail_StraddleBeam";
                case 1 -> "GuidingRail";
                case 2 -> "1067mm_Abt";
                case 3 -> "1067mm_HP_Wood";
                default -> "1067mm";
            };
        }
        return switch (shape) {
            case 0 -> "1067mm_Wood";
            case 1 -> "1435mm_Wood";
            case 2 -> "1067mm_PC";
            case 3 -> "1435mm_PC";
            case 4 -> "1524mm_Wood";
            case 5 -> "762mm_Wood";
            case 6 -> "1524mm_PC";
            case 7 -> "762mm_PC";
            default -> "1067mm";
        };
    }
}
