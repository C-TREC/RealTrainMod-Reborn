package tw.com.c_trec.rtmr.block;

import jp.ngt.rtm.RTMBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * port (guide book): the recommended puddling furnace ("copy this" build of the guide page and its Patchouli preview),
 * also what SurvivalServerSelfTest builds and runs end to end, so the template is known to work.
 * Positions are relative to the pig iron cell, heat source east (ItemPaddle FURNACE_PATTERN[0]; the paddle check accepts
 * all 4 directions). Ground level = the top of layer y - 1 (the pig iron lies on the ground).
 * <ul>
 *   <li>pig iron cell (0, 0, 0): walled on all 4 sides (fluids cannot climb a block), open above;</li>
 *   <li>coke pit (2..3, -1, 0): a 2 x 1 hole one block deep, the heat source of the paddle check (x + 2..3, y - 1..0);
 *   two slots in its north wall, one per pit cell (bellows only heat the column behind the clicked face), clicked
 *   from a trench (2..3, -1, -2) north of them;</li>
 *   <li>"ceiling" (0..3, 1, 0): the paddle only needs these four cells to not see the sky. They stay air under a roof
 *   at y + 3 (on a pillar at x + 4), so the player can stand on the wall (1, 0, 0) under the roof, pour pig iron in from
 *   above and stir it with a left click (pushes the fluid away, into the far wall; a right click pulls it towards the
 *   player);</li>
 *   <li>chimney (-3..-2, 1, 0): open to the sky.</li>
 * </ul>
 */
public final class PuddlingFurnaceLayout {
    public enum Kind {
        COBBLESTONE, SLOT, AIR,
        /** where the pig iron is poured (air in the world; an orange carpet marks it in the preview) */
        PIG_IRON,
        /** the coke pit (air in the world; a black carpet marks it in the preview) */
        COKE
    }

    public record Cell(int x, int y, int z, Kind kind) {
    }

    /** where the player stands to pour the pig iron and stir it: on top of the wall (1, 0, 0) */
    public static final int[] STAND_STIR = {1, 1, 0};
    /** where the player stands to use the bellows on the slots: north of the trench */
    public static final int[] STAND_BELLOWS = {2, 0, -3};
    /** where the player stands to charge the pit (coke, iron) and scoop the pig iron: south of the pit */
    public static final int[] STAND_PIT = {2, 0, 1};
    /** the other side of the pit (on the slots): fluids lying against the south wall are only seen from here */
    public static final int[] STAND_PIT_NORTH = {2, 0, -1};
    /** on the west wall of the pig iron cell: fluids lying against the east wall are only seen from here */
    public static final int[] STAND_STIR_WEST = {-1, 1, 0};
    public static final int[][] SLOTS = {{2, -1, -1}, {3, -1, -1}};
    public static final int[][] PIT = {{2, -1, 0}, {3, -1, 0}};

    private static final List<Cell> CELLS;

    static {
        List<Cell> c = new ArrayList<>();
        // layer y - 2: floors of the pit and the trench
        for (int x = 2; x <= 3; ++x) {
            c.add(new Cell(x, -2, 0, Kind.COBBLESTONE));
            c.add(new Cell(x, -2, -2, Kind.COBBLESTONE));
        }
        // layer y - 1 (ground): pig iron cell floor, pit walls, the two slots, pit, trench
        c.add(new Cell(0, -1, 0, Kind.COBBLESTONE));
        c.add(new Cell(1, -1, 0, Kind.COBBLESTONE));
        c.add(new Cell(4, -1, 0, Kind.COBBLESTONE));
        for (int x = 2; x <= 3; ++x) {
            c.add(new Cell(x, -1, 1, Kind.COBBLESTONE));
            c.add(new Cell(x, -1, -1, Kind.SLOT));
            c.add(new Cell(x, -1, 0, Kind.COKE));
            c.add(new Cell(x, -1, -2, Kind.AIR));
        }
        // layer y: pig iron cell and its 4 walls, open space over the pit, roof pillar
        c.add(new Cell(0, 0, 0, Kind.PIG_IRON));
        c.add(new Cell(-1, 0, 0, Kind.COBBLESTONE));
        c.add(new Cell(1, 0, 0, Kind.COBBLESTONE));
        c.add(new Cell(0, 0, -1, Kind.COBBLESTONE));
        c.add(new Cell(0, 0, 1, Kind.COBBLESTONE));
        c.add(new Cell(2, 0, 0, Kind.AIR));
        c.add(new Cell(3, 0, 0, Kind.AIR));
        c.add(new Cell(4, 0, 0, Kind.COBBLESTONE));
        // layers y + 1, y + 2: under the roof (the paddle's "ceiling" cells at y + 1), chimney, pillar
        for (int x = 0; x <= 3; ++x) {
            c.add(new Cell(x, 1, 0, Kind.AIR));
            c.add(new Cell(x, 2, 0, Kind.AIR));
        }
        c.add(new Cell(-3, 1, 0, Kind.AIR));
        c.add(new Cell(-2, 1, 0, Kind.AIR));
        c.add(new Cell(4, 1, 0, Kind.COBBLESTONE));
        c.add(new Cell(4, 2, 0, Kind.COBBLESTONE));
        // layer y + 3: roof
        for (int x = 0; x <= 4; ++x) {
            c.add(new Cell(x, 3, 0, Kind.COBBLESTONE));
        }
        CELLS = Collections.unmodifiableList(c);
    }

    private PuddlingFurnaceLayout() {
    }

    public static List<Cell> cells() {
        return CELLS;
    }

    /** the block placed in the world for a cell (markers are air) */
    public static Block block(Kind kind) {
        return switch (kind) {
            case COBBLESTONE -> Blocks.COBBLESTONE;
            case SLOT -> RTMBlock.slot;
            default -> Blocks.AIR;
        };
    }

    public static int count(Kind kind) {
        return (int) CELLS.stream().filter(c -> c.kind() == kind).count();
    }
}
