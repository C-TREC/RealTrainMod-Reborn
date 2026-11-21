package tw.com.c_trec.rtmr.ngtlib.block;

import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;

/**
 * The parts of 1.12.2 {@code net.minecraft.block.material.Material} that RTM blocks depend on.
 * 1.20.4 has no Material; its effects are spread over {@code BlockBehaviour.Properties} and block tags
 * (see {@link LegacyBlockProps}). Values reproduce the 1.12.2 vanilla constants.
 */
public class LegacyMaterial {
    // 1.12 MapColor -> 1.20 MapColor: AIR=NONE, GRASS, STONE, IRON=METAL, FOLIAGE=PLANT, OBSIDIAN=COLOR_BLACK, TNT=FIRE
    public static final LegacyMaterial AIR = new LegacyMaterial("air", MapColor.NONE, false, PushReaction.NORMAL, true, false, false, false);
    public static final LegacyMaterial GRASS = new LegacyMaterial("grass", MapColor.GRASS, false, PushReaction.NORMAL, false, false, true, true);
    public static final LegacyMaterial ROCK = new LegacyMaterial("rock", MapColor.STONE, true, PushReaction.NORMAL, false, false, true, true);
    public static final LegacyMaterial IRON = new LegacyMaterial("iron", MapColor.METAL, true, PushReaction.NORMAL, false, false, true, true);
    /** Material(AIR).setTranslucent() */
    public static final LegacyMaterial GLASS = new LegacyMaterial("glass", MapColor.NONE, false, PushReaction.NORMAL, false, false, false, true);
    /** MaterialLogic(FOLIAGE).setNoPushMobility() */
    public static final LegacyMaterial PLANTS = new LegacyMaterial("plants", MapColor.PLANT, false, PushReaction.DESTROY, false, false, false, false);
    /** MaterialLogic(AIR).setNoPushMobility() */
    public static final LegacyMaterial CIRCUITS = new LegacyMaterial("circuits", MapColor.NONE, false, PushReaction.DESTROY, false, false, false, false);
    /** MaterialLiquid(TNT) */
    public static final LegacyMaterial LAVA = new LegacyMaterial("lava", MapColor.FIRE, false, PushReaction.DESTROY, true, true, false, false);

    public final String name;
    public final MapColor mapColor;
    /** Material#setRequiresTool: harvest needs an effective tool (1.20: requiresCorrectToolForDrops + mineable tag) */
    public final boolean requiresTool;
    public final PushReaction pushReaction;
    public final boolean replaceable;
    public final boolean liquid;
    /** Material#isOpaque */
    public final boolean opaque;
    /** Material#blocksMovement */
    public final boolean blocksMovement;

    public LegacyMaterial(String name, MapColor mapColor, boolean requiresTool, PushReaction pushReaction, boolean replaceable,
                          boolean liquid, boolean opaque, boolean blocksMovement) {
        this.name = name;
        this.mapColor = mapColor;
        this.requiresTool = requiresTool;
        this.pushReaction = pushReaction;
        this.replaceable = replaceable;
        this.liquid = liquid;
        this.opaque = opaque;
        this.blocksMovement = blocksMovement;
    }

    /** ItemPickaxe#getDestroySpeed / canHarvestBlock: the pickaxe is effective on rock and iron (and anvil) */
    public boolean isPickaxeMaterial() {
        return this == ROCK || this == IRON;
    }

    @Override
    public String toString() {
        return "LegacyMaterial[" + this.name + "]";
    }
}
